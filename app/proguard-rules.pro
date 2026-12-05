-dontwarn io.github.libxposed.annotation.**
-adaptresourcefilecontents META-INF/xposed/java_init.list
-keep public class dev.cybr47.iossb.hook.StatusBarModule {
    public <init>();
    public *;
}
