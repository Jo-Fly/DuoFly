# Tesseract und Leptonica werden aus C++ heraus über ihre Java-Namen angesprochen.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# ML Kit legt seine Bausteine über den leeren Konstruktor an. Die mitgelieferte Regel behält nur die Klasse,
# und seit AGP 9 fällt der Konstruktor dann weg: Die Texterkennung stürzte in der Release-Fassung ab.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
