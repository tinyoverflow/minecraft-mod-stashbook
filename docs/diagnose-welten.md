# Welten auf Servern vermessen

Auf Servern mit Proxy sehen mehrere Welten für den Client oft gleich aus. Mit dieser Messung finden wir heraus, woran Stashbook sie unterscheiden kann.

## Vorbereitung

1. `stashbook-0.1.0.jar` in den Mod-Ordner einer Instanz mit Minecraft 26.3 legen. Fabric Loader, Fabric API und Fabric Language Kotlin müssen ebenfalls installiert sein.
2. Spiel starten und mit dem Server verbinden.

## Messen

1. Einen Unterserver betreten.
2. `/stashbook world <Name>` eingeben, zum Beispiel `/stashbook world Survival 1`. Der Befehl bleibt im Client, der Server bekommt ihn nicht. Vertippst du dich beim Wort `stashbook`, geht die Eingabe wie jeder unbekannte Befehl an den Server. Im Chat erscheint eine Bestätigung.
3. Dasselbe auf jedem weiteren Unterserver und dort auch im Nether, im Ende und in der Farmwelt.
4. Jeden Ort **ein zweites Mal** betreten und den Befehl mit demselben Namen wiederholen. Nur so zeigt sich, ob die Merkmale gleich bleiben.
5. Auf zwei Unterservern in die Endertruhe schauen und notieren, ob derselbe Inhalt darin liegt.

## Ergebnis

Die Messung steht im Spielordner der Instanz unter `stashbook/worlds.tsv`. Jede Zeile enthält, durch Tabulatoren getrennt: Zeitpunkt, Art der Ankunft, Serveradresse, Dimension, Hash des Seeds, Dimensionstyp, Liste der Welten, Serversoftware und Notiz.

Die Mod verschickt diese Datei nicht. Sie enthält Serveradressen, also vor dem Veröffentlichen unkenntlich machen.
