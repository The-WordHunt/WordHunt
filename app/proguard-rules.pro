# Preserve readable stack traces
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod

# Moshi KSP-generated adapters (com.example.data.remote.cdn.*)
-keep class com.squareup.moshi.** { *; }
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class **JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
    public <init>(com.squareup.moshi.Moshi, java.lang.reflect.Type[]);
}
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# Room entities and database subclasses
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Keep enum valueOf/values for persisted DataStore & JSON snapshots
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Credential Manager / Google ID / Firebase Auth/Firestore reflection hooks
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.example.data.remote.firebase.** { *; }
-dontwarn kotlin.reflect.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

