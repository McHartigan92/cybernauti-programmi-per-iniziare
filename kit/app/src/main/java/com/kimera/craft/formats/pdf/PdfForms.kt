package com.kimera.craft.formats.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDPushButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField

/** Campo di un modulo PDF (AcroForm), in forma semplice per l'interfaccia. */
data class FormField(
    val name: String,
    val label: String,
    val kind: Kind,
    val value: String,
    val options: List<String> = emptyList(),
    val readOnly: Boolean = false,
) {
    enum class Kind { TEXT, MULTILINE, CHECKBOX, RADIO, CHOICE }
}

object PdfForms {

    fun read(doc: PDDocument): List<FormField> {
        val form = doc.documentCatalog.acroForm ?: return emptyList()
        return form.fieldTree.mapNotNull { f -> toField(f) }
    }

    private fun toField(f: PDField): FormField? {
        val name = f.fullyQualifiedName ?: return null
        val label = f.alternateFieldName?.takeIf { it.isNotBlank() } ?: f.partialName ?: name
        val ro = f.isReadOnly
        return when (f) {
            is PDTextField -> FormField(
                name, label,
                if (f.isMultiline) FormField.Kind.MULTILINE else FormField.Kind.TEXT,
                f.value.orEmpty(), readOnly = ro,
            )
            is PDCheckBox -> FormField(name, label, FormField.Kind.CHECKBOX, f.isChecked.toString(), readOnly = ro)
            is PDRadioButton -> FormField(
                name, label, FormField.Kind.RADIO,
                f.value?.takeIf { it != "Off" }.orEmpty(),
                f.onValues.toList().sorted(), ro,
            )
            is PDChoice -> FormField(
                name, label, FormField.Kind.CHOICE,
                f.value.firstOrNull().orEmpty(),
                f.optionsDisplayValues.ifEmpty { f.options }, ro,
            )
            is PDPushButton, is PDSignatureField -> null
            else -> null
        }
    }

    /**
     * Scrive i valori nei campi. Con [flatten] i campi diventano testo fisso (non più modificabile).
     * Restituisce i nomi dei campi che non è stato possibile compilare.
     */
    fun fill(doc: PDDocument, values: Map<String, String>, flatten: Boolean): List<String> {
        val form = doc.documentCatalog.acroForm ?: return emptyList()
        val failed = mutableListOf<String>()
        for ((name, v) in values) {
            val f = form.getField(name) ?: continue
            try {
                when (f) {
                    is PDTextField -> f.value = v
                    is PDCheckBox -> if (v == "true") f.check() else f.unCheck()
                    is PDRadioButton -> if (v.isNotEmpty()) f.value = v
                    is PDChoice -> {
                        // l'interfaccia mostra le etichette: risali al valore di esportazione
                        val idx = f.optionsDisplayValues.indexOf(v)
                        val export = if (idx >= 0 && idx < f.optionsExportValues.size) f.optionsExportValues[idx] else v
                        if (export.isNotEmpty()) f.setValue(export)
                    }
                }
            } catch (e: Exception) {
                failed += name
            }
        }
        if (failed.isNotEmpty()) form.needAppearances = true
        if (flatten) form.flatten()
        return failed
    }
}
