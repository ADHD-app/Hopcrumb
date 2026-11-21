# App-level R8 rules. Libraries ship their own consumer rules.

# WorkManager's database (androidx.work.impl.WorkDatabase_Impl), via com.google.android.play:asset-delivery (Play AI
# packs). Room 2.x creates it reflectively with the no-arg constructor, but room-runtime 2.5.0's consumer rule keeps
# only the class; R8 full mode (AGP 9 default) then drops the constructor and the app crashes at start in
# WorkManagerInitializer ("Failed to create an instance of class androidx.work.impl.WorkDatabase"). Room 3 ships the
# equivalent rule with <init>() itself.
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# ML Kit (genai-prompt → mlkit:common) discovers its components like Firebase: ComponentDiscovery reads the registrar
# class names from the manifest and calls getDeclaredConstructor().newInstance(). Firebase apps get this keep from
# firebase-common; ML Kit's own rules lack it, so R8 full mode removed CommonComponentRegistrar.<init>(), ML Kit never
# initialised and GenerativeModel.checkStatus() never answered (built-in AI stuck on "Checking", tier NONE, build 4).
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# Llamatik streaming callback. libllama_jni.so looks up onDelta / onComplete / onError by name on the object passed to
# LlamaBridge.generateStream / generateJsonStream (LlamatikEngine.asGenStream). Llamatik 2.4.0's consumer rules keep
# only the Stable Diffusion adapter, so R8 renamed them and the first generation in a release build aborted the
# runtime (NoSuchMethodError "onDelta(Ljava/lang/String;)V" in nativeGenerateStream, Pixel 6a, build 3).
-keep interface com.llamatik.core.platform.GenStream { *; }
-keepclassmembers class * implements com.llamatik.core.platform.GenStream {
    public void onDelta(java.lang.String);
    public void onComplete();
    public void onError(java.lang.String);
}
