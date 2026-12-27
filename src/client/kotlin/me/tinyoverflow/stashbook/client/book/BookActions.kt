package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.StoredContainer

/** Was die Seiten vom Buch wollen. */
interface BookActions {
    /** Zeigt rechts den Inhalt. [wanted] ist darin hervorgehoben. */
    fun open(hit: Hit, wanted: ItemKey?)

    fun closeContents()

    /** Markiert den Behälter oder hebt die Markierung auf. Nach dem Markieren schließt sich das Buch. */
    fun mark(hit: Hit)

    fun remove(container: StoredContainer)
}
