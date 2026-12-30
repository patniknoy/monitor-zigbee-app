# JSch finds its classes by name.
-keep class com.jcraft.jsch.** { *; }
# Parts of JSch for desktops and other libraries, not used here.
-dontwarn com.jcraft.jsch.**
-dontwarn org.bouncycastle.**
-dontwarn com.sun.jna.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.slf4j.**
-dontwarn org.newsclub.net.unix.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.crypto.**
-dontwarn java.lang.management.**
