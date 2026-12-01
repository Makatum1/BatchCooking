package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.PlannedMeal
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PdfExportType(val label: String, val fileName: String) {
    SHOPPING_LIST("Lista de la compra", "BatchCooking_Lista_Compra.pdf"),
    RECIPES("Recetas y menú semanal", "BatchCooking_Recetas.pdf"),
    BOTH("Menú completo (Recetas + Compra)", "BatchCooking_Menu_Completo.pdf"),
}

enum class PdfDeliveryMode {
    SHARE,
    PRINT,
}

object PlatoPdfExporter {

    private const val PAGE_WIDTH = 595 // A4 width in points
    private const val PAGE_HEIGHT = 842 // A4 height in points
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)
    private const val FOOTER_LIMIT = PAGE_HEIGHT - 46f

    // PlatoPro Mediterranean Palette
    private val COLOR_TERRACOTTA = Color.rgb(200, 85, 46)
    private val COLOR_TERRACOTTA_LIGHT = Color.rgb(255, 240, 234)
    private val COLOR_OLIVE = Color.rgb(71, 106, 75)
    private val COLOR_OLIVE_LIGHT = Color.rgb(232, 245, 233)
    private val COLOR_SAFFRON = Color.rgb(184, 123, 20)
    private val COLOR_PARCHMENT = Color.rgb(250, 246, 240)
    private val COLOR_BORDER = Color.rgb(231, 218, 205)
    private val COLOR_TEXT_DARK = Color.rgb(35, 31, 29)
    private val COLOR_TEXT_MUTED = Color.rgb(90, 78, 71)

    suspend fun exportAndDeliver(
        context: Context,
        type: PdfExportType,
        deliveryMode: PdfDeliveryMode,
        preferences: UserPreferences,
        meals: List<PlannedMeal>,
        shoppingItems: List<ShoppingItem>,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val pdfFile = generatePdfFile(context, type, preferences, meals, shoppingItems)
                ?: throw IllegalStateException("No se pudo generar el documento PDF.")
            withContext(Dispatchers.Main) {
                when (deliveryMode) {
                    PdfDeliveryMode.SHARE -> sharePdfFile(context, pdfFile, "Batch Cooking · ${type.label}")
                    PdfDeliveryMode.PRINT -> printPdfFile(context, pdfFile, "Batch Cooking - ${type.label}")
                }
            }
            pdfFile
        }
    }

    suspend fun exportSingleRecipeAndDeliver(
        context: Context,
        meal: PlannedMeal,
        currencySymbol: String,
        deliveryMode: PdfDeliveryMode,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeTitle = meal.title.replace("[^a-zA-Z0-9áéíóúÁÉÍÓÚñÑ ]".toRegex(), "").trim()
                .replace(" ", "_").take(32).ifBlank { "Receta" }
            val pdfDocument = PdfDocument()
            val writer = PdfPageWriter(context, pdfDocument, "Receta · ${meal.title}")
            writer.startFirstPage(
                subtitle = "${meal.dayName} · ${meal.mealType} · ${meal.servings} pers.",
            )
            writer.drawRecipeBlock(meal, currencySymbol)
            writer.finish()

            val outputDir = File(context.cacheDir, "shared_docs").apply { mkdirs() }
            val pdfFile = File(outputDir, "BatchCooking_$safeTitle.pdf")
            FileOutputStream(pdfFile).use { fos -> pdfDocument.writeTo(fos) }
            pdfDocument.close()

            withContext(Dispatchers.Main) {
                when (deliveryMode) {
                    PdfDeliveryMode.SHARE -> sharePdfFile(context, pdfFile, "Receta: ${meal.title}")
                    PdfDeliveryMode.PRINT -> printPdfFile(context, pdfFile, "Batch Cooking - ${meal.title}")
                }
            }
            pdfFile
        }
    }

    fun generatePdfFile(
        context: Context,
        type: PdfExportType,
        preferences: UserPreferences,
        meals: List<PlannedMeal>,
        shoppingItems: List<ShoppingItem>,
    ): File? {
        val pdfDocument = PdfDocument()
        return try {
            val currency = preferences.currencySymbol()
            val marketLabel = preferences.formattedSupermarkets()
            val subtitle = "${preferences.servings} pers. · ${preferences.daysCount} días · ${preferences.dietType} · $marketLabel"

            val writer = PdfPageWriter(context, pdfDocument, "Batch Cooking · ${type.label}")
            writer.startFirstPage(subtitle = subtitle)

            // Summary strip
            writer.drawSummaryCard(preferences, meals, shoppingItems, type)

            if (type == PdfExportType.SHOPPING_LIST || type == PdfExportType.BOTH) {
                writer.drawShoppingSection(shoppingItems, currency, marketLabel)
            }

            if (type == PdfExportType.RECIPES || type == PdfExportType.BOTH) {
                if (type == PdfExportType.BOTH && shoppingItems.isNotEmpty() && meals.isNotEmpty()) {
                    writer.startNewPage("Recetas de la semana")
                }
                writer.drawRecipesSection(meals, currency)
            }

            writer.finish()

            val outputDir = File(context.cacheDir, "shared_docs").apply { mkdirs() }
            val pdfFile = File(outputDir, type.fileName)
            FileOutputStream(pdfFile).use { fos -> pdfDocument.writeTo(fos) }
            pdfDocument.close()
            pdfFile
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                pdfDocument.close()
            } catch (_: Exception) {
            }
            null
        }
    }

    fun sharePdfFile(context: Context, pdfFile: File, subject: String) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, "Adjunto el documento PDF generado con Batch Cooking.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Enviar o imprimir PDF"))
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                if (destination == null) {
                    callback.onWriteFailed("Destino de impresión no disponible.")
                    return
                }
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage ?: "Error al imprimir el PDF.")
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    private class PdfPageWriter(
        private val context: Context,
        private val document: PdfDocument,
        private val headerTitle: String,
    ) {
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas = Canvas()
        private var y = 0f

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = COLOR_TEXT_DARK
        }
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            color = COLOR_TEXT_DARK
        }

        fun startFirstPage(subtitle: String) {
            pageNumber = 1
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            currentPage = document.startPage(pageInfo)
            canvas = currentPage!!.canvas

            // Terracotta Mediterranean Header
            paint.color = COLOR_TERRACOTTA
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 112f, paint)

            // Saffron bottom stripe
            paint.color = COLOR_SAFFRON
            canvas.drawRect(0f, 108f, PAGE_WIDTH.toFloat(), 112f, paint)

            // App Icon
            try {
                val bmp = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
                if (bmp != null) {
                    val scaled = Bitmap.createScaledBitmap(bmp, 46, 46, true)
                    canvas.drawBitmap(scaled, MARGIN, 30f, paint)
                    if (scaled !== bmp) bmp.recycle()
                    scaled.recycle()
                }
            } catch (_: Exception) {
            }

            val textX = MARGIN + 58f
            titlePaint.color = Color.WHITE
            titlePaint.textSize = 18f
            canvas.drawText(headerTitle, textX, 50f, titlePaint)

            bodyPaint.color = Color.rgb(255, 236, 228)
            bodyPaint.textSize = 10.5f
            val wrappedSub = wrapText(subtitle, bodyPaint, CONTENT_WIDTH - 64f)
            var subY = 68f
            wrappedSub.take(2).forEach { line ->
                canvas.drawText(line, textX, subY, bodyPaint)
                subY += 14f
            }

            val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
            bodyPaint.textSize = 9f
            canvas.drawText("Generado el $dateStr", PAGE_WIDTH - MARGIN - 96f, 24f, bodyPaint)

            y = 132f
        }

        fun startNewPage(sectionLabel: String = headerTitle) {
            finishCurrentPage()
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            currentPage = document.startPage(pageInfo)
            canvas = currentPage!!.canvas

            paint.color = COLOR_TERRACOTTA
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 44f, paint)
            paint.color = COLOR_SAFFRON
            canvas.drawRect(0f, 42f, PAGE_WIDTH.toFloat(), 44f, paint)

            titlePaint.color = Color.WHITE
            titlePaint.textSize = 12f
            canvas.drawText(sectionLabel, MARGIN, 27f, titlePaint)

            y = 66f
        }

        private fun ensureSpace(neededHeight: Float, sectionLabel: String = headerTitle) {
            if (y + neededHeight > FOOTER_LIMIT) {
                startNewPage(sectionLabel)
            }
        }

        private fun finishCurrentPage() {
            val page = currentPage ?: return
            paint.color = COLOR_BORDER
            paint.strokeWidth = 1f
            canvas.drawLine(MARGIN, PAGE_HEIGHT - 34f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 34f, paint)

            bodyPaint.color = COLOR_TEXT_MUTED
            bodyPaint.textSize = 9f
            canvas.drawText("Batch Cooking · Planificador Inteligente", MARGIN, PAGE_HEIGHT - 18f, bodyPaint)
            canvas.drawText("Página $pageNumber", PAGE_WIDTH - MARGIN - 45f, PAGE_HEIGHT - 18f, bodyPaint)
            document.finishPage(page)
            currentPage = null
        }

        fun finish() {
            finishCurrentPage()
        }

        fun drawSummaryCard(
            preferences: UserPreferences,
            meals: List<PlannedMeal>,
            shoppingItems: List<ShoppingItem>,
            type: PdfExportType,
        ) {
            val currency = preferences.currencySymbol()
            val totalCost = if (shoppingItems.isNotEmpty()) {
                shoppingItems.sumOf { it.estimatedPrice }
            } else {
                meals.sumOf { it.estimatedCost }
            }
            val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 54f)
            paint.color = COLOR_PARCHMENT
            canvas.drawRoundRect(boxRect, 10f, 10f, paint)
            paint.style = Paint.Style.STROKE
            paint.color = COLOR_BORDER
            paint.strokeWidth = 1f
            canvas.drawRoundRect(boxRect, 10f, 10f, paint)
            paint.style = Paint.Style.FILL

            titlePaint.color = COLOR_TERRACOTTA
            titlePaint.textSize = 11f
            canvas.drawText("Resumen del plan (${type.label})", MARGIN + 14f, y + 20f, titlePaint)

            bodyPaint.color = COLOR_TEXT_DARK
            bodyPaint.textSize = 10f
            val budgetText = if (preferences.weeklyBudget <= 0.0) "Ilimitado" else "${"%.0f".format(preferences.weeklyBudget)}$currency"
            val infoLine = "Presupuesto: $budgetText · " +
                "Estimado: ${"%.2f".format(totalCost)}$currency · " +
                "${meals.size} platos · ${shoppingItems.size} productos"
            canvas.drawText(infoLine, MARGIN + 14f, y + 38f, bodyPaint)

            y += 70f
        }

        fun drawShoppingSection(
            shoppingItems: List<ShoppingItem>,
            currency: String,
            marketLabel: String,
        ) {
            ensureSpace(50f, "Lista de la compra")
            drawSectionHeader("Lista de la compra ($marketLabel)")

            if (shoppingItems.isEmpty()) {
                bodyPaint.color = COLOR_TEXT_MUTED
                bodyPaint.textSize = 10.5f
                canvas.drawText("No hay productos en la lista de la compra.", MARGIN, y + 14f, bodyPaint)
                y += 30f
                return
            }

            val grouped = shoppingItems.groupBy { it.category.ifBlank { "Otros" } }
            grouped.forEach { (category, items) ->
                ensureSpace(34f, "Lista de la compra")

                // Category pill bar
                val catRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f)
                paint.color = COLOR_OLIVE_LIGHT
                canvas.drawRoundRect(catRect, 6f, 6f, paint)
                titlePaint.color = COLOR_OLIVE
                titlePaint.textSize = 10.5f
                canvas.drawText("$category (${items.size})", MARGIN + 10f, y + 15f, titlePaint)
                y += 28f

                items.forEach { item ->
                    ensureSpace(22f, "Lista de la compra")
                    val check = if (item.purchased) "[✓]" else "[ ]"
                    bodyPaint.color = if (item.purchased) COLOR_TEXT_MUTED else COLOR_TEXT_DARK
                    bodyPaint.textSize = 10f

                    val marketTag = item.supermarket.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    val qtyTag = item.quantity.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    val leftText = "$check ${item.name}$qtyTag$marketTag"
                    val trimmedLeft = if (leftText.length > 68) leftText.take(65) + "..." else leftText
                    canvas.drawText(trimmedLeft, MARGIN + 8f, y + 12f, bodyPaint)

                    if (item.estimatedPrice > 0.0) {
                        val priceText = "${"%.2f".format(item.estimatedPrice)}$currency"
                        titlePaint.color = COLOR_OLIVE
                        titlePaint.textSize = 10f
                        canvas.drawText(priceText, PAGE_WIDTH - MARGIN - 48f, y + 12f, titlePaint)
                    }
                    y += 18f
                }
                y += 6f
            }

            val total = shoppingItems.sumOf { it.estimatedPrice }
            ensureSpace(28f, "Lista de la compra")
            paint.color = COLOR_BORDER
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint)
            y += 16f
            titlePaint.color = COLOR_TERRACOTTA
            titlePaint.textSize = 11.5f
            canvas.drawText(
                "Total estimado de la compra: ${"%.2f".format(total)}$currency",
                MARGIN,
                y,
                titlePaint,
            )
            y += 24f
        }

        fun drawRecipesSection(meals: List<PlannedMeal>, currency: String) {
            ensureSpace(50f, "Recetas de la semana")
            drawSectionHeader("Recetas del menú semanal")

            if (meals.isEmpty()) {
                bodyPaint.color = COLOR_TEXT_MUTED
                bodyPaint.textSize = 10.5f
                canvas.drawText("Aún no hay recetas generadas en el plan semanal.", MARGIN, y + 14f, bodyPaint)
                y += 30f
                return
            }

            meals.forEach { meal ->
                drawRecipeBlock(meal, currency)
            }
        }

        fun drawRecipeBlock(meal: PlannedMeal, currency: String) {
            ensureSpace(120f, "Recetas · ${meal.dayName}")

            // Recipe Title Banner
            val headerRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 36f)
            paint.color = COLOR_TERRACOTTA_LIGHT
            canvas.drawRoundRect(headerRect, 8f, 8f, paint)

            titlePaint.color = COLOR_TERRACOTTA
            titlePaint.textSize = 9.5f
            canvas.drawText(
                "${meal.dayName.uppercase()} · ${meal.mealType.uppercase()} · ${meal.prepMinutes} MIN · ${meal.calories} KCAL · ${"%.2f".format(meal.estimatedCost)}$currency",
                MARGIN + 10f,
                y + 14f,
                titlePaint,
            )

            titlePaint.color = COLOR_TEXT_DARK
            titlePaint.textSize = 12f
            val safeTitle = if (meal.title.length > 62) meal.title.take(59) + "..." else meal.title
            canvas.drawText(safeTitle, MARGIN + 10f, y + 29f, titlePaint)
            y += 44f

            if (meal.description.isNotBlank()) {
                bodyPaint.color = COLOR_TEXT_MUTED
                bodyPaint.textSize = 9.5f
                wrapText(meal.description, bodyPaint, CONTENT_WIDTH - 12f).forEach { line ->
                    ensureSpace(15f, "Recetas · ${meal.title}")
                    canvas.drawText(line, MARGIN + 6f, y + 10f, bodyPaint)
                    y += 13f
                }
                y += 4f
            }

            // Ingredients
            if (meal.ingredients.isNotEmpty()) {
                ensureSpace(22f, "Recetas · ${meal.title}")
                titlePaint.color = COLOR_OLIVE
                titlePaint.textSize = 10f
                canvas.drawText("Ingredientes (${meal.servings} pers.):", MARGIN + 6f, y + 11f, titlePaint)
                y += 16f

                bodyPaint.color = COLOR_TEXT_DARK
                bodyPaint.textSize = 9.5f
                meal.ingredients.forEach { ing ->
                    wrapText("• $ing", bodyPaint, CONTENT_WIDTH - 20f).forEach { line ->
                        ensureSpace(14f, "Recetas · ${meal.title}")
                        canvas.drawText(line, MARGIN + 12f, y + 10f, bodyPaint)
                        y += 13f
                    }
                }
                y += 4f
            }

            // Steps
            if (meal.steps.isNotEmpty()) {
                ensureSpace(22f, "Recetas · ${meal.title}")
                titlePaint.color = COLOR_TERRACOTTA
                titlePaint.textSize = 10f
                canvas.drawText("Preparación:", MARGIN + 6f, y + 11f, titlePaint)
                y += 16f

                bodyPaint.color = COLOR_TEXT_DARK
                bodyPaint.textSize = 9.5f
                meal.steps.forEachIndexed { idx, step ->
                    wrapText("${idx + 1}. $step", bodyPaint, CONTENT_WIDTH - 20f).forEach { line ->
                        ensureSpace(14f, "Recetas · ${meal.title}")
                        canvas.drawText(line, MARGIN + 12f, y + 10f, bodyPaint)
                        y += 13f
                    }
                    y += 2f
                }
            }

            // Chef tip
            if (meal.chefTip.isNotBlank()) {
                ensureSpace(24f, "Recetas · ${meal.title}")
                bodyPaint.color = COLOR_SAFFRON
                bodyPaint.textSize = 9f
                wrapText("Consejo: ${meal.chefTip}", bodyPaint, CONTENT_WIDTH - 16f).forEach { line ->
                    ensureSpace(13f, "Recetas · ${meal.title}")
                    canvas.drawText(line, MARGIN + 8f, y + 10f, bodyPaint)
                    y += 12f
                }
            }

            y += 14f
        }

        private fun drawSectionHeader(title: String) {
            titlePaint.color = COLOR_TERRACOTTA
            titlePaint.textSize = 14f
            canvas.drawText(title, MARGIN, y + 14f, titlePaint)
            y += 20f
            paint.color = COLOR_TERRACOTTA
            paint.strokeWidth = 1.5f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint)
            y += 12f
        }

        private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
            val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.isEmpty()) return emptyList()
            val lines = mutableListOf<String>()
            var current = StringBuilder(words.first())
            for (i in 1 until words.size) {
                val candidate = "${current} ${words[i]}"
                if (paint.measureText(candidate) <= maxWidth) {
                    current.append(" ").append(words[i])
                } else {
                    lines.add(current.toString())
                    current = StringBuilder(words[i])
                }
            }
            lines.add(current.toString())
            return lines
        }
    }
}
