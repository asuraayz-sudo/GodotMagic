/**************************************************************************/
/*  GodotMagicKeepAliveService.kt                                         */
/**************************************************************************/
/*                         This file is part of:                          */
/*                             GODOT ENGINE                               */
/*                        https://godotengine.org                         */
/**************************************************************************/
/* Copyright (c) 2014-present Godot Engine contributors (see AUTHORS.md). */
/* Copyright (c) 2007-2014 Juan Linietsky, Ariel Manzur.                  */
/*                                                                        */
/* Permission is hereby granted, free of charge, to any person obtaining  */
/* a copy of this software and associated documentation files (the        */
/* "Software"), to deal in the Software without restriction, including    */
/* without limitation the rights to use, copy, modify, merge, publish,    */
/* distribute, sublicense, and/or sell copies of the Software, and to     */
/* permit persons to whom the Software is furnished to do so, subject to  */
/* the following conditions:                                              */
/*                                                                        */
/* The above copyright notice and this permission notice shall be         */
/* included in all copies or substantial portions of the Software.        */
/*                                                                        */
/* THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,        */
/* EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF     */
/* MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. */
/* IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY   */
/* CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT,   */
/* TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE      */
/* SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.                 */
/**************************************************************************/

package org.godotengine.editor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

class GodotMagicKeepAliveService : Service() {
	companion object {
		private const val CHANNEL_ID = "godotmagic_editor"
		private const val NOTIFICATION_ID = 1917

		fun start(context: Context) {
			val intent = Intent(context, GodotMagicKeepAliveService::class.java)
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
				context.startForegroundService(intent)
			} else {
				context.startService(intent)
			}
		}

		fun stop(context: Context) {
			context.stopService(Intent(context, GodotMagicKeepAliveService::class.java))
		}
	}

	override fun onBind(intent: Intent?): IBinder? = null

	@Suppress("DEPRECATION")
	override fun onCreate() {
		super.onCreate()
		createNotificationChannel()

		val openEditor = Intent(this, GodotEditor::class.java).apply {
			addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
		}
		val contentIntent = PendingIntent.getActivity(
			this,
			0,
			openEditor,
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
		)

		val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			Notification.Builder(this, CHANNEL_ID)
		} else {
			Notification.Builder(this)
		}
		builder
			.setSmallIcon(R.drawable.ic_stat_godotmagic)
			.setContentTitle(getString(R.string.keep_alive_notification_title))
			.setContentText(getString(R.string.keep_alive_notification_text))
			.setContentIntent(contentIntent)
			.setCategory(Notification.CATEGORY_SERVICE)
			.setOngoing(true)
			.setOnlyAlertOnce(true)
			.setShowWhen(false)
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
			builder.setPriority(Notification.PRIORITY_LOW)
		}
		val notification = builder.build()

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
			startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
		} else {
			startForeground(NOTIFICATION_ID, notification)
		}
	}

	override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

	override fun onDestroy() {
		stopForeground(Service.STOP_FOREGROUND_REMOVE)
		super.onDestroy()
	}

	private fun createNotificationChannel() {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
			return
		}
		val manager = getSystemService(NotificationManager::class.java)
		val channel = NotificationChannel(
			CHANNEL_ID,
			getString(R.string.keep_alive_channel_name),
			NotificationManager.IMPORTANCE_LOW,
		).apply {
			description = getString(R.string.keep_alive_channel_description)
			setShowBadge(false)
		}
		manager.createNotificationChannel(channel)
	}
}
