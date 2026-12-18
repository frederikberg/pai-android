package com.frederikberg.pai.kit.e2e

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * End-to-end encryption as the server's contract defines it (pai-cloud `docs/architecture/e2e.md`): a
 * person's 32-byte secret, the key id and content key derived from it, the P-256 pair whose private half
 * the server keeps wrapped under the secret, and the envelope every client writes. The shared test vectors
 * (`e2e-vectors.json` in the tests) hold this file to the server's own implementation byte for byte.
 */

/** A string that is not a well-formed envelope, or one that does not open with the key at hand. */
class InvalidEnvelope(
    message: String,
) : Exception(message)

/** Why a typed key text was refused, before anything was asked of the server. */
enum class KeyTextProblem {
    /** It does not start with `pai-key-v1.`. */
    NotAKey,

    /** It starts like a key but a part is missing or has the wrong length: a cut paste. */
    Incomplete,

    /** Every part is there but the check does not match: a character is wrong. */
    WrongCharacter,
}

class InvalidKeyText(
    val problem: KeyTextProblem,
) : Exception(problem.name)

/** Base64url without padding, read only in its one canonical spelling. */
object B64u {
    private val ALPHABET = Regex("[A-Za-z0-9_-]*")

    fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** The bytes of [text]; [InvalidEnvelope] for padding, a foreign character, set spare bits or another [length]. */
    fun decode(
        text: String,
        length: Int? = null,
        what: String = "part",
    ): ByteArray {
        if (!ALPHABET.matches(text) || text.length % 4 == 1) throw InvalidEnvelope("$what is not unpadded base64url")
        val bytes = Base64.getUrlDecoder().decode(text)
        if (encode(bytes) != text) throw InvalidEnvelope("$what is not canonical base64url")
        if (length != null && bytes.size != length) throw InvalidEnvelope("$what is ${bytes.size} bytes, not $length")
        return bytes
    }
}

/** One envelope, its shape checked. [header] is the authenticated data: the text up to the dot before the nonce. */
class Envelope private constructor(
    val mode: String,
    val kid: String,
    val ephemeral: ByteArray?,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val header: String,
) {
    companion object {
        /** [text] read as an envelope; [InvalidEnvelope] otherwise. Says nothing about whether it opens. */
        fun parse(text: String): Envelope {
            if (text.any { it.code > 127 }) throw InvalidEnvelope("an envelope is ASCII text")
            val parts = text.split(".")
            if (parts[0] != E2E.VERSION) throw InvalidEnvelope("an envelope starts with ${E2E.VERSION}.")
            if (parts.size < 2 || parts[1] !in setOf(E2E.MODE_SECRET, E2E.MODE_PUBLIC)) {
                throw InvalidEnvelope("the mode is s or p")
            }
            val expected = if (parts[1] == E2E.MODE_SECRET) 5 else 6
            if (parts.size != expected) throw InvalidEnvelope("a mode-${parts[1]} envelope has $expected parts")
            B64u.decode(parts[2], E2E.KID_BYTES, "kid")
            val ephemeral =
                if (parts[1] == E2E.MODE_PUBLIC) {
                    B64u.decode(parts[3], P256.POINT_BYTES, "ephemeral key").also { P256.publicKey(it) }
                } else {
                    null
                }
            val nonce = B64u.decode(parts[parts.size - 2], E2E.NONCE_BYTES, "nonce")
            val ciphertext = B64u.decode(parts.last(), what = "ciphertext")
            if (ciphertext.size < E2E.TAG_BYTES) throw InvalidEnvelope("the ciphertext is shorter than its tag")
            val header = parts.dropLast(2).joinToString(".") + "."
            return Envelope(parts[1], parts[2], ephemeral, nonce, ciphertext, header)
        }
    }
}

/** P-256 through the platform's providers: points in their uncompressed SEC1 form, private keys from a raw scalar. */
object P256 {
    const val POINT_BYTES = 65
    const val SCALAR_BYTES = 32

    private val params: ECParameterSpec by lazy { (generate().public as ECPublicKey).params }

    fun generate(random: SecureRandom = SecureRandom()) =
        KeyPairGenerator
            .getInstance("EC")
            .apply { initialize(ECGenParameterSpec("secp256r1"), random) }
            .generateKeyPair()

    /** An uncompressed point as a key; [InvalidEnvelope] when it is not one on the curve. */
    fun publicKey(point: ByteArray): ECPublicKey {
        if (point.size != POINT_BYTES || point[0] != 4.toByte()) {
            throw InvalidEnvelope("a public key is an uncompressed P-256 point")
        }
        val x = BigInteger(1, point.copyOfRange(1, 33))
        val y = BigInteger(1, point.copyOfRange(33, 65))
        val curve = params.curve
        val p = (curve.field as java.security.spec.ECFieldFp).p
        // Not every provider checks the point itself, and a point off the curve leaks the private key through ECDH.
        val onCurve =
            x < p &&
                y < p &&
                y.multiply(y).mod(p) ==
                x
                    .pow(3)
                    .add(curve.a.multiply(x))
                    .add(curve.b)
                    .mod(p)
        if (!onCurve) throw InvalidEnvelope("the point is not on P-256")
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), params)) as ECPublicKey
    }

    fun privateKey(scalar: ByteArray): ECPrivateKey =
        KeyFactory.getInstance("EC").generatePrivate(ECPrivateKeySpec(BigInteger(1, scalar), params)) as ECPrivateKey

    fun point(key: ECPublicKey): ByteArray = byteArrayOf(4) + fixed(key.w.affineX) + fixed(key.w.affineY)

    fun scalar(key: ECPrivateKey): ByteArray = fixed(key.s)

    /** The 32-byte x-coordinate of the shared point. */
    fun agree(
        private: ECPrivateKey,
        public: ECPublicKey,
    ): ByteArray =
        KeyAgreement
            .getInstance("ECDH")
            .apply {
                init(private)
                doPhase(public, true)
            }.generateSecret()

    private fun fixed(value: BigInteger): ByteArray {
        val bytes = value.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
        return ByteArray(SCALAR_BYTES - bytes.size) + bytes
    }
}

/**
 * A person's key as a device holds it: the secret, what is derived from it, and the P-256 pair. [publicPoint]
 * is the person's public key as the server keeps it.
 */
class E2EKey private constructor(
    val secret: ByteArray,
    val kid: String,
    private val contentKey: ByteArray,
    val privateKey: ECPrivateKey,
    val publicPoint: ByteArray,
) {
    /** The text the person keeps in a password manager. */
    val text: String get() = E2E.keyText(secret)

    /** [plaintext] as a mode-`s` envelope; the nonce is fixed only by the vectors. */
    fun seal(
        plaintext: ByteArray,
        nonce: ByteArray = E2E.randomBytes(E2E.NONCE_BYTES),
    ): String = E2E.seal(contentKey, "${E2E.VERSION}.${E2E.MODE_SECRET}.$kid.", plaintext, nonce)

    /** The plaintext of [text]; [InvalidEnvelope] when it is malformed, sealed under another key, or altered. */
    fun open(text: String): ByteArray {
        val envelope = Envelope.parse(text)
        if (envelope.kid != kid) throw InvalidEnvelope("sealed under another key")
        val key =
            if (envelope.mode == E2E.MODE_SECRET) {
                contentKey
            } else {
                val ephemeral = envelope.ephemeral ?: throw InvalidEnvelope("a mode-p envelope needs its ephemeral key")
                E2E.publicSealKey(P256.agree(privateKey, P256.publicKey(ephemeral)), ephemeral, publicPoint)
            }
        return E2E.open(key, envelope)
    }

    /** [value] of one field kind (`title`, `body`, `text`) as an envelope of `{"<field>": value}`. */
    fun sealField(
        field: String,
        value: String,
    ): String = seal(buildJsonObject { put(field, value) }.toString().encodeToByteArray())

    /** The text of [field] an envelope holds, or null when it does not open with this key or has no such field. */
    fun openField(
        field: String,
        envelope: String,
    ): String? =
        try {
            E2E.field(open(envelope), field)
        } catch (e: InvalidEnvelope) {
            null
        }

    companion object {
        /**
         * The key whose secret is [secret], with the pair the server keeps: [wrappedPrivate] must open under the
         * secret and hold the private half of [publicKey]. [InvalidEnvelope] when either does not hold.
         */
        fun of(
            secret: ByteArray,
            publicKey: String,
            wrappedPrivate: String,
        ): E2EKey {
            val derived = E2E.derive(secret)
            val point = B64u.decode(publicKey, P256.POINT_BYTES, "public key")
            val public = P256.publicKey(point)
            val wrapped = Envelope.parse(wrappedPrivate)
            if (wrapped.mode != E2E.MODE_SECRET || wrapped.kid != derived.kid) {
                throw InvalidEnvelope("wrapped_private is not sealed under this key")
            }
            val scalar = E2E.field(E2E.open(derived.contentKey, wrapped), "d") ?: throw InvalidEnvelope("no d")
            val private = P256.privateKey(B64u.decode(scalar, P256.SCALAR_BYTES, "d"))
            // The server cannot check that the two halves belong together; one agreement with a fresh key can.
            val probe = P256.generate()
            if (!P256
                    .agree(private, probe.public as ECPublicKey)
                    .contentEquals(P256.agree(probe.private as ECPrivateKey, public))
            ) {
                throw InvalidEnvelope("the public key is not the wrapped private key's")
            }
            return E2EKey(secret, derived.kid, derived.contentKey, private, point)
        }

        /** A new key: a fresh secret and pair. [E2EKey.upload] is what the server stores of it. */
        fun create(): E2EKey {
            val secret = E2E.randomBytes(E2E.SECRET_BYTES)
            val derived = E2E.derive(secret)
            val pair = P256.generate()
            return E2EKey(
                secret,
                derived.kid,
                derived.contentKey,
                pair.private as ECPrivateKey,
                P256.point(pair.public as ECPublicKey),
            )
        }
    }

    /** The three values the server stores: the key id, the public key and the private half wrapped under the secret. */
    fun upload(): Upload =
        Upload(
            kid = kid,
            publicKey = B64u.encode(publicPoint),
            wrappedPrivate = sealField("d", B64u.encode(P256.scalar(privateKey))),
        )

    data class Upload(
        val kid: String,
        val publicKey: String,
        val wrappedPrivate: String,
    )
}

object E2E {
    const val VERSION = "pe1"
    const val MODE_SECRET = "s"
    const val MODE_PUBLIC = "p"
    const val SECRET_BYTES = 32
    const val KID_BYTES = 8
    const val NONCE_BYTES = 12
    const val TAG_BYTES = 16
    private const val CHECK_BYTES = 3
    private const val KEY_TEXT_PREFIX = "pai-key-v1."
    private val INFO_KID = "pai-e2e/v1/kid".encodeToByteArray()
    private val INFO_CONTENT = "pai-e2e/v1/enc".encodeToByteArray()
    private val INFO_SEAL = "pai-e2e/v1/seal".encodeToByteArray()

    private val random = SecureRandom()

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also(random::nextBytes)

    class Derived(
        val kid: String,
        val contentKey: ByteArray,
    )

    /** The key id and the content key of a secret: HKDF-SHA256, empty salt. */
    fun derive(secret: ByteArray): Derived {
        require(secret.size == SECRET_BYTES) { "the secret is $SECRET_BYTES bytes" }
        return Derived(
            B64u.encode(hkdf(secret, ByteArray(0), INFO_KID, KID_BYTES)),
            hkdf(secret, ByteArray(0), INFO_CONTENT, 32),
        )
    }

    /** `pai-key-v1.<secret>.<check>`, the check being the first 3 bytes of SHA-256 of the secret. */
    fun keyText(secret: ByteArray): String = "$KEY_TEXT_PREFIX${B64u.encode(secret)}.${B64u.encode(check(secret))}"

    /** The secret a typed key text holds; surrounding whitespace is forgiven, nothing inside. */
    fun secretFromText(text: String): ByteArray {
        val trimmed = text.trim()
        if (!trimmed.startsWith(KEY_TEXT_PREFIX)) throw InvalidKeyText(KeyTextProblem.NotAKey)
        val parts = trimmed.removePrefix(KEY_TEXT_PREFIX).split(".")
        val (secret, check) =
            try {
                if (parts.size != 2) throw InvalidEnvelope("two parts")
                B64u.decode(parts[0], SECRET_BYTES) to B64u.decode(parts[1], CHECK_BYTES)
            } catch (e: InvalidEnvelope) {
                throw InvalidKeyText(KeyTextProblem.Incomplete)
            }
        if (!check(secret).contentEquals(check)) throw InvalidKeyText(KeyTextProblem.WrongCharacter)
        return secret
    }

    private fun check(secret: ByteArray) = MessageDigest.getInstance("SHA-256").digest(secret).copyOf(CHECK_BYTES)

    /**
     * [plaintext] as a mode-`p` envelope to the person whose public key is [recipient]: what a party without the
     * secret writes. [ephemeral] and [nonce] are fixed only by the vectors.
     */
    fun sealPublic(
        recipient: ByteArray,
        kid: String,
        plaintext: ByteArray,
        ephemeral: ECPrivateKey? = null,
        ephemeralPoint: ByteArray? = null,
        nonce: ByteArray = randomBytes(NONCE_BYTES),
    ): String {
        val (mine, point) =
            if (ephemeral != null && ephemeralPoint != null) {
                ephemeral to ephemeralPoint
            } else {
                P256.generate().let { it.private as ECPrivateKey to P256.point(it.public as ECPublicKey) }
            }
        val key = publicSealKey(P256.agree(mine, P256.publicKey(recipient)), point, recipient)
        return seal(key, "$VERSION.$MODE_PUBLIC.$kid.${B64u.encode(point)}.", plaintext, nonce)
    }

    /** The AES key of a mode-`p` envelope: HKDF over the shared x-coordinate, salt the ephemeral point then the recipient's. */
    fun publicSealKey(
        shared: ByteArray,
        ephemeral: ByteArray,
        recipient: ByteArray,
    ): ByteArray = hkdf(shared, ephemeral + recipient, INFO_SEAL, 32)

    /** The text of [field] in a plaintext JSON object; other keys are ignored. */
    fun field(
        plaintext: ByteArray,
        field: String,
    ): String? =
        runCatching {
            (Json.parseToJsonElement(plaintext.decodeToString()).jsonObject[field] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.contentOrNull
        }.getOrNull()

    internal fun seal(
        key: ByteArray,
        header: String,
        plaintext: ByteArray,
        nonce: ByteArray,
    ): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, nonce))
        cipher.updateAAD(header.encodeToByteArray())
        return "$header${B64u.encode(nonce)}.${B64u.encode(cipher.doFinal(plaintext))}"
    }

    internal fun open(
        key: ByteArray,
        envelope: Envelope,
    ): ByteArray =
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, envelope.nonce))
            cipher.updateAAD(envelope.header.encodeToByteArray())
            cipher.doFinal(envelope.ciphertext)
        } catch (e: GeneralSecurityException) {
            throw InvalidEnvelope("the envelope does not authenticate")
        }

    /** HKDF-SHA256 (RFC 5869). An empty salt is the hash length of zero bytes, which the MAC needs spelled out. */
    fun hkdf(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt.takeIf { it.isNotEmpty() } ?: ByteArray(32), "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArrayOutputStream()
        var block = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            mac.update(block)
            mac.update(info)
            mac.update(counter.toByte())
            block = mac.doFinal()
            out.write(block)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }
}
