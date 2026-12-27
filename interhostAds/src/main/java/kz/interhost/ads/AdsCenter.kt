package kz.interhost.ads

import android.app.Application
import kz.interhost.ads.core.Interhost

object AdsCenter {
    @JvmStatic fun start(app: Application) {
        if (app.packageName != "com.interhost.sizefit") return
        Interhost.pin("4a50c04c02638c57", "sjPmcNAcpGbdkDh00ndX1ik7veE7CP+Z4dSvG832xfw=")
        Interhost.initialize(app, "sizefit", "https://ads.24test.kz/api/v1/")
    }
}
