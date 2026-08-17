package com.example.sos_app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log

import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel


class MainActivity : FlutterActivity() {

    companion object {

        private const val TAG =
            "MainActivity"

        private const val METHOD_CHANNEL =
            "sos_sms"

        private const val STATUS_CHANNEL =
            "sos_status"

        private const val LOCATION_PERMISSION_REQUEST =
            2001

        private const val BLUETOOTH_PERMISSION_REQUEST =
            2002
    }

    private var statusEventSink:
            EventChannel.EventSink? = null

    private var statusListener:
            ((String) -> Unit)? = null

    // =========================================================
    // ACTIVITY CREATE
    // =========================================================

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(
            savedInstanceState
        )

        Log.d(
            TAG,
            "MainActivity created"
        )

        requestRequiredPermissions()
    }

    // =========================================================
    // FLUTTER ENGINE
    // =========================================================

    override fun configureFlutterEngine(
        flutterEngine: FlutterEngine
    ) {

        super.configureFlutterEngine(
            flutterEngine
        )

        // =====================================================
        // METHOD CHANNEL
        // =====================================================

        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            METHOD_CHANNEL
        ).setMethodCallHandler { call, result ->

            when (
                call.method
            ) {

                // -------------------------------------------------
                // START SOS SERVICE
                // -------------------------------------------------

                "startBleService" -> {

                    Log.d(
                        TAG,
                        "Starting SOS BLE service"
                    )

                    if (
                        !hasRequiredPermissions()
                    ) {

                        requestRequiredPermissions()

                        result.error(
                            "PERMISSION_REQUIRED",
                            "Required permissions are not granted",
                            null
                        )

                        return@setMethodCallHandler
                    }

                    startSosService()

                    result.success(
                        "SOS service started"
                    )
                }

                // -------------------------------------------------
                // STOP SOS SERVICE
                // -------------------------------------------------

                "stopBleService" -> {

                    Log.d(
                        TAG,
                        "Stopping SOS BLE service"
                    )

                    stopSosService()

                    result.success(
                        "SOS service stopped"
                    )
                }

                else -> {

                    result.notImplemented()
                }
            }
        }

        // =====================================================
        // EVENT CHANNEL
        // =====================================================

        EventChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            STATUS_CHANNEL
        ).setStreamHandler(
            object :
                EventChannel.StreamHandler {

                override fun onListen(
                    arguments: Any?,
                    events:
                        EventChannel.EventSink?
                ) {

                    Log.d(
                        TAG,
                        "Flutter status listener attached"
                    )

                    statusEventSink =
                        events

                    statusListener =
                        { status ->

                            runOnUiThread {

                                statusEventSink
                                    ?.success(
                                        status
                                    )
                            }
                        }

                    BleSosService
                        .setStatusListener(
                            statusListener
                        )
                }

                override fun onCancel(
                    arguments: Any?
                ) {

                    Log.d(
                        TAG,
                        "Flutter status listener detached"
                    )

                    BleSosService
                        .clearStatusListener()

                    statusListener =
                        null

                    statusEventSink =
                        null
                }
            }
        )
    }

    // =========================================================
    // START SOS SERVICE
    // =========================================================

    private fun startSosService() {

        val intent =
            Intent(
                this,
                BleSosService::class.java
            )

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.O
        ) {

            ContextCompat
                .startForegroundService(
                    this,
                    intent
                )

        } else {

            startService(
                intent
            )
        }
    }

    // =========================================================
    // STOP SOS SERVICE
    // =========================================================

    private fun stopSosService() {

        val intent =
            Intent(
                this,
                BleSosService::class.java
            )

        intent.action =
            "STOP_SOS_SERVICE"

        startService(
            intent
        )
    }

    // =========================================================
    // PERMISSIONS
    // =========================================================

    private fun requestRequiredPermissions() {

        val permissions =
            mutableListOf<String>()

        // -----------------------------------------------------
        // LOCATION
        // -----------------------------------------------------

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission
                    .ACCESS_FINE_LOCATION
            ) !=
            PackageManager.PERMISSION_GRANTED
        ) {

            permissions.add(
                Manifest.permission
                    .ACCESS_FINE_LOCATION
            )
        }

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission
                    .ACCESS_COARSE_LOCATION
            ) !=
            PackageManager.PERMISSION_GRANTED
        ) {

            permissions.add(
                Manifest.permission
                    .ACCESS_COARSE_LOCATION
            )
        }

        // -----------------------------------------------------
        // BLUETOOTH
        // -----------------------------------------------------

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.S
        ) {

            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission
                        .BLUETOOTH_SCAN
                ) !=
                PackageManager.PERMISSION_GRANTED
            ) {

                permissions.add(
                    Manifest.permission
                        .BLUETOOTH_SCAN
                )
            }

            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission
                        .BLUETOOTH_CONNECT
                ) !=
                PackageManager.PERMISSION_GRANTED
            ) {

                permissions.add(
                    Manifest.permission
                        .BLUETOOTH_CONNECT
                )
            }
        }

        // -----------------------------------------------------
        // REQUEST
        // -----------------------------------------------------

        if (
            permissions.isNotEmpty()
        ) {

            ActivityCompat.requestPermissions(
                this,
                permissions.toTypedArray(),
                LOCATION_PERMISSION_REQUEST
            )
        }
    }

    // =========================================================
    // CHECK PERMISSIONS
    // =========================================================

    private fun hasRequiredPermissions():
            Boolean {

        val location =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission
                    .ACCESS_FINE_LOCATION
            ) ==
                    PackageManager
                        .PERMISSION_GRANTED

        if (!location) {
            return false
        }

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.S
        ) {

            val scan =
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission
                        .BLUETOOTH_SCAN
                ) ==
                        PackageManager
                            .PERMISSION_GRANTED

            val connect =
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission
                        .BLUETOOTH_CONNECT
                ) ==
                        PackageManager
                            .PERMISSION_GRANTED

            return scan && connect
        }

        return true
    }

    // =========================================================
    // PERMISSION RESULT
    // =========================================================

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {

        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (
            requestCode ==
            LOCATION_PERMISSION_REQUEST
        ) {

            Log.d(
                TAG,
                "Permission request completed"
            )

            var allGranted =
                true

            for (
                result in grantResults
            ) {

                if (
                    result !=
                    PackageManager
                        .PERMISSION_GRANTED
                ) {

                    allGranted =
                        false

                    break
                }
            }

            if (allGranted) {

                Log.d(
                    TAG,
                    "All requested permissions granted"
                )

            } else {

                Log.e(
                    TAG,
                    "Some permissions were denied"
                )
            }
        }
    }

    // =========================================================
    // ACTIVITY DESTROY
    // =========================================================

    override fun onDestroy() {

        Log.d(
            TAG,
            "MainActivity destroyed"
        )

        BleSosService
            .clearStatusListener()

        statusListener =
            null

        statusEventSink =
            null

        super.onDestroy()
    }
}