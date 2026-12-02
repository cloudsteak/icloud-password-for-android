package app.icloudjelszavak.autofill

import android.app.assist.AssistStructure
import android.view.View
import android.view.autofill.AutofillId

data class ParsedInput(
    val id: AutofillId?,
    val hints: List<String>,
    val inputType: Int,
    val signal: String?,
    val isEdit: Boolean,
    val text: String?,
)

data class ParsedForm(
    val webDomain: String?,
    val usernameIds: List<AutofillId>,
    val passwordIds: List<AutofillId>,
    val save: SaveDraft?,
)

object LoginStructureParser {
    fun parse(structure: AssistStructure): ParsedForm {
        val inputs = mutableListOf<ParsedInput>()
        var webDomain: String? = null
        for (window in 0 until structure.windowNodeCount) {
            val root = structure.getWindowNodeAt(window).rootViewNode ?: continue
            webDomain = webDomain ?: root.webDomain?.takeIf { it.isNotBlank() }
            walk(root, inputs) { domain ->
                if (webDomain.isNullOrBlank() && domain.isNotBlank()) webDomain = domain
            }
        }
        val indexed = inputs.map {
            IndexedInput(
                role = FieldClassifier.role(it.hints, it.inputType, it.signal),
                isEdit = it.isEdit,
                text = it.text,
            )
        }
        val selection = LoginFieldSelection.select(indexed)
        return ParsedForm(
            webDomain = webDomain,
            usernameIds = selection.usernameIndexes.mapNotNull { inputs[it].id },
            passwordIds = selection.passwordIndexes.mapNotNull { inputs[it].id },
            save = SaveSelection.choose(
                usernameValues = selection.usernameIndexes.map { inputs[it].text },
                passwordValues = selection.passwordIndexes.map { inputs[it].text },
                url = webDomain,
            ),
        )
    }

    private fun walk(
        node: AssistStructure.ViewNode,
        inputs: MutableList<ParsedInput>,
        onDomain: (String) -> Unit,
    ) {
        if (node.visibility != View.VISIBLE) return
        node.webDomain?.let(onDomain)
        val hints = node.autofillHints?.toList().orEmpty()
        val signal = htmlSignal(node)
        val className = node.className.orEmpty()
        val isEdit = className.contains("EditText") || className.contains("AutoCompleteTextView")
        val text = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()
        val interesting = hints.isNotEmpty() || signal != null || isEdit || passwordType(node.inputType)
        if (interesting) {
            inputs += ParsedInput(
                id = node.autofillId,
                hints = hints,
                inputType = node.inputType,
                signal = signal,
                isEdit = isEdit,
                text = text,
            )
        }
        for (child in 0 until node.childCount) {
            walk(node.getChildAt(child), inputs, onDomain)
        }
    }

    private fun passwordType(inputType: Int): Boolean =
        FieldClassifier.role(emptyList(), inputType, null) == InputRole.PASSWORD

    private fun htmlSignal(node: AssistStructure.ViewNode): String? {
        val attributes = node.htmlInfo?.attributes ?: return null
        val parts = mutableListOf<String>()
        for (index in 0 until attributes.size) {
            val attribute = attributes[index]
            val key = attribute.first?.lowercase() ?: continue
            val value = attribute.second?.lowercase() ?: continue
            if (key in HTML_KEYS) parts += value
        }
        node.hint?.let { parts += it.lowercase() }
        return parts.joinToString(" ").ifBlank { null }
    }

    private val HTML_KEYS = setOf("autocomplete", "type", "name", "id", "placeholder")
}
