package com.captaintorch.vault.nfc

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.nfc.tech.IsoDep
import android.os.Handler
import android.os.Looper

/** Wraps Android reader mode: while active, a tapped card is read with [EmvReader]. */
object NfcCardReader {

    enum class Availability { READY, OFF, MISSING }

    fun availability(context: Context): Availability {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return Availability.MISSING
        return if (adapter.isEnabled) Availability.READY else Availability.OFF
    }

    fun start(activity: Activity, onResult: (Result<NfcCard>) -> Unit) {
        val adapter = NfcAdapter.getDefaultAdapter(activity)
        if (adapter == null || !adapter.isEnabled) {
            onResult(Result.failure(EmvException("NFC is turned off")))
            return
        }
        val main = Handler(Looper.getMainLooper())
        adapter.enableReaderMode(
            activity,
            { tag ->
                val result = runCatching {
                    val iso = IsoDep.get(tag) ?: throw EmvException("This card doesn't support contactless reading.")
                    iso.use {
                        it.connect()
                        it.timeout = 5_000
                        EmvReader(transceive = { apdu -> it.transceive(apdu) }).read()
                    }
                }.recoverCatching { e ->
                    throw if (e is EmvException) e else EmvException("The card moved away too quickly. Hold it still and try again.")
                }
                main.post { onResult(result) }
            },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null,
        )
    }

    fun stop(activity: Activity) {
        runCatching { NfcAdapter.getDefaultAdapter(activity)?.disableReaderMode(activity) }
    }
}
