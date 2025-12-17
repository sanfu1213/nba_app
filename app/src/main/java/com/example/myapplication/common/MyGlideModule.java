package com.example.myapplication.common;

import android.content.Context;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.Registry;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.module.AppGlideModule;

import java.io.InputStream;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

@GlideModule
public final class MyGlideModule extends AppGlideModule {

    private static final String UA = "Mozilla/5.0 (Android) AppleWebKit/537.36 Chrome Mobile";
    private static final String REF = "https://www.nba.com/";

    @Override
    public void registerComponents(@NonNull Context context, @NonNull Glide glide, @NonNull Registry registry) {
        Interceptor headerInterceptor = chain -> {
            Request orig = chain.request();
            String host = orig.url().host();
            Request.Builder b = orig.newBuilder();
            if ("cdn.nba.com".equalsIgnoreCase(host) || "assets.nba.com".equalsIgnoreCase(host)) {
                b.header("Referer", REF).header("User-Agent", UA);
            }
            return chain.proceed(b.build());
        };

        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(headerInterceptor)
                .retryOnConnectionFailure(true)
                .build();

        registry.replace(
                GlideUrl.class,
                InputStream.class,
                new OkHttpUrlLoader.Factory(client)
        );
    }

    @Override public boolean isManifestParsingEnabled() { return false; }
}