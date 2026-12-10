package fr.hydroscope.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetChoiceTest {
    private val items = listOf("station:A", "station:B", "station:C", "temperature:T")

    @Test fun emptyChoiceKeepsAutomaticOrder() = assertEquals(items, WidgetChoice.apply(items, emptyList()) { it })

    @Test fun choiceFiltersAndOrders() =
        assertEquals(listOf("temperature:T", "station:C"), WidgetChoice.apply(items, listOf("temperature:T", "station:Z", "station:C")) { it })

    @Test fun choiceOfRemovedFavoritesFallsBack() = assertEquals(items, WidgetChoice.apply(items, listOf("station:Z")) { it })
}
