package com.proxari.android.data.shizuku

import com.proxari.android.IUserService
import kotlin.system.exitProcess

class ShizukuUserService : IUserService.Stub() {
	
	override fun destroy() {
		exitProcess(0)
	}
	
	override fun runShellCommand(cmd : String?) {
		Thread {
			Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd)).waitFor()
		}.start()
	}
}