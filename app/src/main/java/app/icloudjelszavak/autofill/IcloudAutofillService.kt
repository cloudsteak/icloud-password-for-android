package app.icloudjelszavak.autofill

import android.app.PendingIntent
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import app.icloudjelszavak.IcloudJelszavakApp
import app.icloudjelszavak.R
import app.icloudjelszavak.vault.Credential
import app.icloudjelszavak.vault.DomainMatch
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class IcloudAutofillService : AutofillService() {
    private val requestCodes = AtomicInteger(1)

    override fun onFillRequest(request: FillRequest, signal: CancellationSignal, callback: FillCallback) {
        try {
            if (signal.isCanceled) return
            val structure = request.fillContexts.lastOrNull()?.structure
            if (structure == null) {
                callback.onSuccess(null)
                return
            }
            val parsed = LoginStructureParser.parse(structure)
            if (parsed.passwordIds.isEmpty()) {
                callback.onSuccess(null)
                return
            }
            val credentials = runBlocking(Dispatchers.IO) {
                (application as IcloudJelszavakApp).repository.credentialsForAutofill()
            }
            if (signal.isCanceled) return
            if (credentials.isEmpty()) {
                callback.onSuccess(null)
                return
            }
            val matched = credentials.filter { DomainMatch.matches(it.url, parsed.webDomain) }.take(MAX_SUGGESTIONS)
            val builder = FillResponse.Builder()
            if (matched.isNotEmpty()) {
                matched.forEach { credential ->
                    builder.addDataset(
                        authenticatedDataset(
                            parsed = parsed,
                            title = credential.title,
                            subtitle = credential.username,
                            credentialId = credential.id,
                            picker = false,
                        ),
                    )
                }
                if (credentials.size > matched.size) {
                    builder.addDataset(pickerDataset(parsed))
                }
            } else {
                builder.addDataset(pickerDataset(parsed))
            }
            callback.onSuccess(builder.build())
        } catch (_: Exception) {
            if (!signal.isCanceled) callback.onSuccess(null)
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        try {
            val save = request.fillContexts.lastOrNull()?.structure?.let(LoginStructureParser::parse)?.save
            if (save != null) {
                runBlocking(Dispatchers.IO) {
                    (application as IcloudJelszavakApp).repository.saveFromAutofill(
                        username = save.username,
                        password = save.password,
                        url = save.url,
                    )
                }
            }
        } catch (_: Exception) {
            // A mentés hibája nem kerül naplóba, mert a mezők titkot tartalmazhatnak.
        }
        callback.onSuccess()
    }

    private fun pickerDataset(parsed: ParsedForm): Dataset = authenticatedDataset(
        parsed = parsed,
        title = getString(R.string.autofill_picker_title),
        subtitle = getString(R.string.autofill_picker_subtitle),
        credentialId = null,
        picker = true,
    )

    @Suppress("DEPRECATION")
    private fun authenticatedDataset(
        parsed: ParsedForm,
        title: String,
        subtitle: String,
        credentialId: String?,
        picker: Boolean,
    ): Dataset {
        val presentation = presentation(title, subtitle)
        val intent = Intent(this, AutofillAuthActivity::class.java).apply {
            putExtra(AutofillExtras.CREDENTIAL_ID, credentialId)
            putExtra(AutofillExtras.PICKER, picker)
            putParcelableArrayListExtra(AutofillExtras.USERNAME_IDS, ArrayList(parsed.usernameIds))
            putParcelableArrayListExtra(AutofillExtras.PASSWORD_IDS, ArrayList(parsed.passwordIds))
        }
        val pending = PendingIntent.getActivity(
            this,
            requestCodes.getAndIncrement(),
            intent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
        )
        val builder = Dataset.Builder(presentation)
            .setAuthentication(pending.intentSender)
        parsed.usernameIds.forEach { id -> builder.setValue(id, AutofillValue.forText("")) }
        parsed.passwordIds.forEach { id -> builder.setValue(id, AutofillValue.forText("")) }
        return builder.build()
    }

    private fun presentation(title: String, subtitle: String): RemoteViews =
        RemoteViews(packageName, R.layout.autofill_remote_item).apply {
            setTextViewText(R.id.autofill_title, title)
            setTextViewText(R.id.autofill_subtitle, subtitle)
        }

    companion object {
        private const val MAX_SUGGESTIONS = 8

        @Suppress("DEPRECATION")
        fun datasetWithSecret(
            packageName: String,
            usernameIds: List<AutofillId>,
            passwordIds: List<AutofillId>,
            credential: Credential,
        ): Dataset {
            val presentation = RemoteViews(packageName, R.layout.autofill_remote_item).apply {
                setTextViewText(R.id.autofill_title, credential.title)
                setTextViewText(R.id.autofill_subtitle, credential.username)
            }
            val builder = Dataset.Builder(presentation)
            usernameIds.forEach { id ->
                builder.setValue(id, AutofillValue.forText(credential.username))
            }
            passwordIds.forEach { id ->
                builder.setValue(id, AutofillValue.forText(credential.password))
            }
            return builder.build()
        }
    }
}
