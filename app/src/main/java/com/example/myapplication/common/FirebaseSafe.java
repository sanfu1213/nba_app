// app/src/main/java/com/example/myapplication/common/FirebaseSafe.java
package com.example.myapplication.common;

import android.content.Context;
import android.widget.Toast;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestore;

public final class FirebaseSafe {
    private FirebaseSafe() {}
    public static FirebaseFirestore getDbOrNull(Context ctx) {
        try {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                FirebaseApp.initializeApp(ctx);
            }
            return FirebaseFirestore.getInstance();
        } catch (Throwable t) {
            Toast.makeText(ctx, "雲端不可用，僅顯示本機畫面", Toast.LENGTH_LONG).show();
            return null;
        }
    }
}