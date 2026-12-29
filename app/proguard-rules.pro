# Правила ProGuard для teiker-vpn.
# libbox (sing-box) и его PlatformInterface вызываются через рефлексию —
# при включённой минификации их нельзя переименовывать.
-keep class com.sagernet.libbox.** { *; }
-keep interface com.sagernet.libbox.** { *; }
-dontwarn com.sagernet.libbox.**
