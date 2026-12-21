# Room entities/DAOs and Health Connect ship their own consumer rules.
# Keep line numbers so crash reports are readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Household sync: MariaDB JDBC driver (loaded by name, uses reflection for options)
-keep class org.mariadb.jdbc.** { *; }
-dontwarn com.sun.jna.**
-dontwarn waffle.**
-dontwarn org.osgi.**
-dontwarn javax.management.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn org.slf4j.**
-dontwarn javax.security.auth.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.transaction.**
