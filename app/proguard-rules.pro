# Le librerie usate (Room, WorkManager, kotlinx.serialization, Google Play Services)
# portano con sé le proprie regole R8. Qui solo quello che serve in più.
-keepattributes SourceFile,LineNumberTable

# Glance crea le azioni dei tocchi sul widget con newInstance(), ma la sua regola tiene solo il nome
# della classe: senza il costruttore ogni tocco (spunta, stella, cambio lista) fallisce in silenzio.
-keepclassmembers class * implements androidx.glance.appwidget.action.ActionCallback {
    <init>();
}
