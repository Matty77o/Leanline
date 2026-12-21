# Room entities/DAOs and Health Connect ship their own consumer rules.
# Keep line numbers so crash reports are readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Household sync: MySQL JDBC driver (loaded by name, uses reflection for options and character sets)
-keep class com.mysql.jdbc.** { *; }
-dontwarn com.mysql.jdbc.**
-dontwarn com.mchange.**
-dontwarn org.jboss.**
-dontwarn javax.xml.stream.**
-dontwarn javax.sql.rowset.**
-dontwarn java.sql.**
-dontwarn javax.sql.**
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
