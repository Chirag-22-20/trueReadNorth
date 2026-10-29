package com.sujanix.truereadlink.utils

import com.sujanix.truereadlink.ui.i18n.tr

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.widget.Toast
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject


class ConnectivityCallback @Inject constructor(
    @ApplicationContext private val context: Context
): ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
        super.onAvailable(network)


    }

    override fun onLost(network: Network) {
        super.onLost(network)
        Toast.makeText(context, context.tr("Internet connection lost"), Toast.LENGTH_LONG).show()
    }

    override fun onUnavailable() {
        super.onUnavailable()
        Toast.makeText(context, context.tr("No Internet connection available"), Toast.LENGTH_LONG).show()
    }
}