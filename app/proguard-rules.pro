# kotlinx.serialization, OkHttp, Compose, Glance et WorkManager fournissent leurs propres règles.
# Les DTO @Serializable sont couverts par les règles de kotlinx.serialization.

# Garde les numéros de ligne dans les stack traces de release.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Paho MQTT (commandes à distance) : modules réseau chargés par ServiceLoader et messages par ResourceBundle.
-keep class org.eclipse.paho.client.mqttv3.** { *; }
-keepnames class org.eclipse.paho.client.mqttv3.** { *; }
-dontwarn org.eclipse.paho.client.mqttv3.**
