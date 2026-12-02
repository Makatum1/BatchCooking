package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.DailyAiQuotaManager
import com.example.data.model.CulinaryOptions
import com.example.data.model.UserPreferences
import com.example.data.pdf.PdfExportType
import com.example.data.repository.PlatoLocalRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("BatchCooking", appName)
  }

  @Test
  fun `daily ai quota enforces 3 uses and blocks at zero`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("platopro_ai_quota", Context.MODE_PRIVATE).edit().clear().commit()

    val quota = DailyAiQuotaManager(context)
    assertEquals(3, quota.remainingUses.value)
    assertTrue(quota.hasRemainingUses())

    assertEquals(2, quota.consumeUse())
    assertEquals(1, quota.consumeUse())
    assertEquals(0, quota.consumeUse())
    assertFalse(quota.hasRemainingUses())
    assertEquals(0, quota.consumeUse())
  }

  @Test
  fun `supermarkets have exact casing and no predefined default`() {
    assertTrue(CulinaryOptions.supermarkets.contains("SuperDumbo"))
    assertTrue(CulinaryOptions.supermarkets.contains("LESCO"))
    assertTrue(CulinaryOptions.supermarkets.contains("Mercadona"))
    assertTrue(CulinaryOptions.supermarkets.contains("Lidl"))
    assertTrue(CulinaryOptions.appliances.contains("Thermomix"))

    val defaultPrefs = UserPreferences()
    assertTrue(defaultPrefs.selectedSupermarketsList().isEmpty())

    val multiMarketPrefs = defaultPrefs.copy(
      preferredSupermarket = "Mercadona, Lidl",
      dietType = "Mediterránea, Alta en proteína",
    )
    assertEquals(listOf("Mercadona", "Lidl"), multiMarketPrefs.selectedSupermarketsList())
    assertEquals(listOf("Mediterránea", "Alta en proteína"), multiMarketPrefs.selectedDietsList())
  }

  @Test
  fun `local guest repository persists preferences and shopping items`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("platopro_guest_storage", Context.MODE_PRIVATE).edit().clear().commit()

    val repo = PlatoLocalRepository(context)
    val prefs = UserPreferences(userId = "guest_local", daysCount = 5, preferredSupermarket = "Mercadona, Lidl")
    assertTrue(repo.savePreferences("guest_local", prefs).isSuccess)
    assertEquals("Mercadona, Lidl", repo.observePreferences("guest_local").first()?.preferredSupermarket)

    assertTrue(repo.addShoppingItem("guest_local", "Leche", "2 L", "Lácteos y Huevos", 1.80, "Lidl").isSuccess)
    val items = repo.observeShoppingItems("guest_local").first()
    assertEquals(1, items.size)
    assertEquals("Lidl", items.first().supermarket)
  }

  @Test
  fun `pdf export types and file provider paths are configured`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(3, PdfExportType.entries.size)
    assertEquals("BatchCooking_Lista_Compra.pdf", PdfExportType.SHOPPING_LIST.fileName)
    assertEquals("BatchCooking_Recetas.pdf", PdfExportType.RECIPES.fileName)
    assertEquals("BatchCooking_Menu_Completo.pdf", PdfExportType.BOTH.fileName)

    val parser = context.resources.getXml(R.xml.file_paths)
    org.junit.Assert.assertNotNull(parser)
  }
}
