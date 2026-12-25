-keep class com.tzerone.tzphotoedit.model.** { *; }
-keep class com.tzerone.tzphotoedit.filters.** { *; }
-keep class com.tzerone.tzphotoedit.engine.U2NetpEngine { *; }
-keep class com.tzerone.tzphotoedit.engine.render.Native3DGlRenderer { *; }
-keep class jp.co.cyberagent.android.gpuimage.** { *; }
-keep class com.google.android.filament.** { *; }

# Google AI Edge LiteRT runtime (u2netp.tflite background remover; exposes org.tensorflow.lite.Interpreter)
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# MapLibre Earcut4j polygon triangulator (3D text & shape caps)
-keep class org.maplibre.earcut4j.** { *; }
