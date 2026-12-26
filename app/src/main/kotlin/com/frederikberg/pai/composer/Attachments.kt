package com.frederikberg.pai.composer

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.drafts.ReadingMark
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One file on the message. */
data class AttachmentChip(
    val id: String,
    val name: String,
    val state: ChipState,
    /** How a picture going to the model as text stands; null for a file that goes as the file it is. */
    val reading: ReadingMark? = null,
    /** The picture's bytes, drawn as a thumbnail; null for any other file and for a picture another device added. */
    val picture: PictureBytes? = null,
    /** Another device added this picture, so only its name is here. */
    val isPicture: Boolean = picture != null,
)

/** Bytes compared by identity: a picture never changes under its chip. */
class PictureBytes(
    val bytes: ByteArray,
)

enum class ChipState {
    /** On its way to the draft. */
    Uploading,

    /** On the draft, or another device put it there. */
    Ready,

    /** The upload failed; the bytes still travel with the message, and a tap puts it on the draft. */
    Failed,
}

/** The picture in [source] at no more than about [edge] pixels, decoded off the main thread; null until it is there. */
@Composable
fun rememberPicture(
    source: PictureBytes?,
    edge: Int,
): ImageBitmap? {
    val picture by produceState<ImageBitmap?>(null, source, edge) {
        value = source?.let { withContext(Dispatchers.Default) { decode(it.bytes, edge) } }
    }
    return picture
}

private fun decode(
    bytes: ByteArray,
    edge: Int,
): ImageBitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    val longest = maxOf(options.outWidth, options.outHeight)
    if (longest <= 0) return null
    var sample = 1
    while (longest / (sample * 2) >= edge) sample *= 2
    return BitmapFactory
        .decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?.asImageBitmap()
}

/** What travels with the message: pictures as thumbnails, other files by name, each with an X. */
@Composable
internal fun Attachments(
    chips: List<AttachmentChip>,
    onRemove: (String) -> Unit,
    onRetry: (String) -> Unit,
    onOpen: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag(ComposerTags.ATTACHMENTS),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        chips.forEach { chip ->
            val tap = { if (chip.state == ChipState.Failed) onRetry(chip.id) else onOpen(chip.id) }
            if (chip.picture != null) {
                Thumbnail(chip, onRemove, tap)
            } else {
                PaiChip(
                    word(chip)?.let { stringResource(R.string.compose_chip_named, chip.name, stringResource(it)) }
                        ?: chip.name,
                    Modifier.widthIn(max = 260.dp),
                    icon =
                        when {
                            chip.state == ChipState.Failed -> PaiIcons.refresh
                            chip.isPicture -> PaiIcons.image
                            else -> PaiIcons.description
                        },
                    hue = if (chip.state == ChipState.Failed) PaiHue.Amber else null,
                    onRemove = { onRemove(chip.id) },
                    onClick = if (chip.state == ChipState.Failed || chip.isPicture) tap else null,
                )
            }
        }
    }
    val failed = chips.any { it.state == ChipState.Failed }
    val unread = chips.firstOrNull { it.reading?.goesAsPicture == true }?.reading
    val sentence =
        when {
            failed -> R.string.compose_chips_failed
            unread == ReadingMark.NoText -> R.string.compose_chip_no_text_problem
            unread != null -> R.string.compose_chip_not_read_problem
            else -> null
        }
    if (sentence != null) {
        Text(
            stringResource(sentence),
            style = PaiType.meta,
            color = PaiColors.current.amber.text,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** How the file stands, where there is something to say. */
private fun word(chip: AttachmentChip): Int? =
    when {
        chip.state == ChipState.Uploading -> R.string.compose_chip_on_its_way
        chip.reading == ReadingMark.Text -> R.string.compose_chip_as_text
        chip.reading == ReadingMark.Reading -> R.string.compose_chip_being_read
        else -> null
    }

@Composable
private fun Thumbnail(
    chip: AttachmentChip,
    onRemove: (String) -> Unit,
    onTap: () -> Unit,
) {
    val colors = PaiColors.current
    val picture = rememberPicture(chip.picture, THUMBNAIL_EDGE)
    val description =
        when (chip.state) {
            ChipState.Uploading -> stringResource(R.string.compose_chip_uploading, chip.name)
            ChipState.Failed -> stringResource(R.string.compose_chip_failed, chip.name)
            ChipState.Ready -> chip.name
        }
    Column(Modifier.widthIn(max = 128.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // The X sits on the corner with a full touch target of its own, so the picture is drawn in from the edge.
        Box(Modifier.size(80.dp, 76.dp)) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.field)
                    .clickable(onClickLabel = null, role = Role.Image, onClick = onTap),
                contentAlignment = Alignment.Center,
            ) {
                if (picture != null) {
                    Image(picture, description, Modifier.size(64.dp), contentScale = ContentScale.Crop)
                } else {
                    PaiIcon(PaiIcons.image, description, tint = colors.on3)
                }
                if (chip.state == ChipState.Failed) {
                    Box(Modifier.background(colors.card, CircleShape).padding(6.dp)) {
                        PaiIcon(PaiIcons.refresh, null, tint = colors.amber.text, size = 20.dp)
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .clickable(role = Role.Button) { onRemove(chip.id) }
                    .padding(start = 8.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.background(colors.on, CircleShape).padding(3.dp)) {
                    PaiIcon(
                        PaiIcons.close,
                        stringResource(R.string.compose_remove_attachment, chip.name),
                        tint = colors.bg,
                        size = 16.dp,
                    )
                }
            }
        }
        val word = word(chip)
        if (word != null) Text(stringResource(word), style = PaiType.meta, color = colors.on3, maxLines = 1)
    }
}

private const val THUMBNAIL_EDGE = 256
