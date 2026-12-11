package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.fixtures.FixtureInterceptor
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import okhttp3.OkHttpClient

/** An [ApiClient] answered by [interceptor]'s canned routes. */
fun fixtureApi(interceptor: FixtureInterceptor): ApiClient =
    ApiClient(
        RequestFactory("https://pai.example.com", "Test phone") { AuthMode.None },
        OkHttpClient.Builder().addInterceptor(interceptor).build(),
    )
