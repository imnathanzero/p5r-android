# Keep JNI bridge class and native methods invoked by libp5rimport.so
-keep class io.github.p5rrecomp.Importer {
    public static native <methods>;
    native <methods>;
}

# Keep Android entry points declared in AndroidManifest.xml
-keep public class io.github.p5rrecomp.Launcher { *; }
-keep public class io.github.p5rrecomp.ImportActivity { *; }
-keep public class io.github.p5rrecomp.ControlsEditor { *; }
-keep public class io.github.p5rrecomp.LogProvider { *; }
