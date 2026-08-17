package com.example.sos_app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.SmsManager
import android.util.Log

import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat

import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

import java.util.UUID


class BleSosService : Service() {

    companion object {

        private const val TAG =
            "BleSosService"

        // =====================================================
        // ESP32
        // =====================================================

        private const val ESP32_MAC =
            "F4:2D:C9:70:05:EE"

        private const val ESP32_NAME =
            "SOS_ESP32"

        // =====================================================
        // BLE UUIDs
        // =====================================================

        private val SERVICE_UUID: UUID =
            UUID.fromString(
                "12345678-1234-1234-1234-1234567890ab"
            )

        private val CHARACTERISTIC_UUID: UUID =
            UUID.fromString(
                "abcdefab-1234-1234-1234-1234567890ab"
            )

        private val CLIENT_CHARACTERISTIC_CONFIG_UUID: UUID =
            UUID.fromString(
                "00002902-0000-1000-8000-00805f9b34fb"
            )

        // =====================================================
        // ESP32 messages
        // =====================================================

        private const val ACCIDENT_MESSAGE =
            "ACCIDENT_DETECTED"

        private const val NORMAL_MESSAGE =
            "NORMAL"

        // =====================================================
        // Notification
        // =====================================================

        private const val CHANNEL_ID =
            "SOS_BLE_SERVICE"

        private const val NOTIFICATION_ID =
            1001

        // =====================================================
        // Accident protection
        // =====================================================

        private const val ACCIDENT_COOLDOWN_MS =
            60_000L

        // =====================================================
        // GPS
        // =====================================================

        /*
         * Maximum time allowed to obtain a fresh
         * GPS/location fix.
         */
        private const val LOCATION_TIMEOUT_MS =
            20_000L

        /*
         * If the last known location is used,
         * we prefer a recent location.
         */
        private const val MAX_LOCATION_AGE_MS =
            5 * 60 * 1000L

        // =====================================================
        // Status listener
        // =====================================================

        private var statusListener:
                ((String) -> Unit)? = null

        private var currentStatus =
            "STOPPED"

        /*
         * MainActivity uses this to receive the
         * current SOS service status.
         */
        fun setStatusListener(
            listener: ((String) -> Unit)?
        ) {

            statusListener =
                listener

            listener?.invoke(
                currentStatus
            )
        }

        fun clearStatusListener() {

            statusListener =
                null
        }
    }

    // =========================================================
    // BLUETOOTH
    // =========================================================

    private lateinit var bluetoothManager:
            BluetoothManager

    private lateinit var bluetoothAdapter:
            BluetoothAdapter

    private var bluetoothScanner:
            BluetoothLeScanner? = null

    private var bluetoothGatt:
            BluetoothGatt? = null

    // =========================================================
    // LOCATION
    // =========================================================

    private lateinit var fusedLocationClient:
            FusedLocationProviderClient

    private lateinit var locationManager:
            LocationManager

    private val mainHandler =
        Handler(
            Looper.getMainLooper()
        )

    private var locationCallback:
            LocationListener? = null

    private var locationTimeoutRunnable:
            Runnable? = null

    private var locationRequestInProgress =
        false

    // =========================================================
    // STATE
    // =========================================================

    private var isScanning =
        false

    private var isConnected =
        false

    private var isConnecting =
        false

    private var lastAccidentTime =
        0L

    // =========================================================
    // SERVICE CREATE
    // =========================================================

    override fun onCreate() {

        super.onCreate()

        publishStatus(
            "SERVICE_STARTED"
        )

        Log.d(
            TAG,
            "SOS BLE Service created"
        )

        initializeBluetooth()

        initializeLocation()

        createNotificationChannel()

        startForeground(
            NOTIFICATION_ID,
            createNotification(
                "Waiting for SOS ESP32..."
            )
        )

        startBleScan()
    }

    // =========================================================
    // START COMMAND
    // =========================================================

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        when (
            intent?.action
        ) {

            "STOP_SOS_SERVICE" -> {

                Log.d(
                    TAG,
                    "Stop SOS service command received"
                )

                stopBleService()

                return START_NOT_STICKY
            }
        }

        return START_STICKY
    }

    // =========================================================
    // STATUS
    // =========================================================

    private fun publishStatus(
        status: String
    ) {

        currentStatus =
            status

        statusListener?.invoke(
            status
        )

        Log.d(
            TAG,
            "SOS STATUS: $status"
        )
    }

    // =========================================================
    // STOP SERVICE
    // =========================================================

    private fun stopBleService() {

        Log.d(
            TAG,
            "Stopping SOS BLE service"
        )

        publishStatus(
            "STOPPED"
        )

        stopBleScan()

        stopLocationRequest()

        try {

            bluetoothGatt
                ?.disconnect()

            bluetoothGatt
                ?.close()

        } catch (
            e: Exception
        ) {

            Log.e(
                TAG,
                "Error closing BLE",
                e
            )
        }

        bluetoothGatt =
            null

        isConnected =
            false

        isConnecting =
            false

        stopForeground(
            STOP_FOREGROUND_REMOVE
        )

        stopSelf()
    }

    // =========================================================
    // BLUETOOTH INITIALIZATION
    // =========================================================

    private fun initializeBluetooth() {

        bluetoothManager =
            getSystemService(
                BLUETOOTH_SERVICE
            ) as BluetoothManager

        bluetoothAdapter =
            bluetoothManager.adapter

        bluetoothScanner =
            bluetoothAdapter
                .bluetoothLeScanner
    }

    // =========================================================
    // LOCATION INITIALIZATION
    // =========================================================

    private fun initializeLocation() {

        fusedLocationClient =
            LocationServices
                .getFusedLocationProviderClient(
                    this
                )

        locationManager =
            getSystemService(
                LOCATION_SERVICE
            ) as LocationManager
    }

    // =========================================================
    // BLE SCANNING
    // =========================================================

    private fun startBleScan() {

        if (isScanning) {
            return
        }

        if (
            isConnected ||
            isConnecting
        ) {

            return
        }

        if (
            !hasBluetoothPermissions()
        ) {

            Log.e(
                TAG,
                "Bluetooth permissions not granted"
            )

            publishStatus(
                "BLUETOOTH_PERMISSION_REQUIRED"
            )

            updateNotification(
                "Bluetooth permission required"
            )

            return
        }

        if (
            !bluetoothAdapter.isEnabled
        ) {

            Log.e(
                TAG,
                "Bluetooth is disabled"
            )

            publishStatus(
                "BLUETOOTH_OFF"
            )

            updateNotification(
                "Please turn on Bluetooth"
            )

            return
        }

        val scanner =
            bluetoothScanner

        if (scanner == null) {

            Log.e(
                TAG,
                "BLE scanner unavailable"
            )

            publishStatus(
                "SCANNER_UNAVAILABLE"
            )

            return
        }

        Log.d(
            TAG,
            "Starting BLE scan..."
        )

        publishStatus(
            "SEARCHING"
        )

        updateNotification(
            "Searching for SOS ESP32..."
        )

        isScanning =
            true

        val scanSettings =
            ScanSettings.Builder()
                .setScanMode(
                    ScanSettings
                        .SCAN_MODE_LOW_LATENCY
                )
                .build()

        try {

            scanner.startScan(
                null,
                scanSettings,
                scanCallback
            )

        } catch (
            e: SecurityException
        ) {

            isScanning =
                false

            Log.e(
                TAG,
                "Unable to start BLE scan",
                e
            )

            publishStatus(
                "SCAN_ERROR"
            )
        }
    }

    // =========================================================
    // BLE SCAN CALLBACK
    // =========================================================
    
    companion object {

        private const val TAG = "BleSosService"

        private var statusListener:
            ((String) -> Unit)? = null

        fun setStatusListener(
            listener: (String) -> Unit
        ) {
            statusListener = listener
        }

        fun clearStatusListener() {
            statusListener = null
        }

        private fun sendStatus(
            status: String
        ) {
            Log.d(
                TAG,
                "SOS STATUS: $status"
            )

            statusListener?.invoke(status)
        }
    }

    private val scanCallback =
        object : ScanCallback() {

            override fun onScanResult(
                callbackType: Int,
                result: ScanResult
            ) {

                val device =
                    result.device

                val deviceAddress =
                    device.address

                val deviceName =
                    try {

                        result.scanRecord
                            ?.deviceName
                            ?: device.name

                    } catch (
                        e: SecurityException
                    ) {

                        null
                    }

                Log.d(
                    TAG,
                    "Found BLE device: " +
                            "$deviceName / " +
                            "$deviceAddress"
                )

                // -------------------------------------------------
                // MAC ADDRESS
                // -------------------------------------------------

                if (
                    deviceAddress.equals(
                        ESP32_MAC,
                        ignoreCase = true
                    )
                ) {

                    Log.d(
                        TAG,
                        "ESP32 MAC matched!"
                    )

                    stopBleScan()

                    connectToEsp32(
                        device
                    )

                    return
                }

                // -------------------------------------------------
                // DEVICE NAME
                // -------------------------------------------------

                if (
                    deviceName ==
                    ESP32_NAME
                ) {

                    Log.d(
                        TAG,
                        "ESP32 name matched!"
                    )

                    stopBleScan()

                    connectToEsp32(
                        device
                    )
                }
            }

            override fun onScanFailed(
                errorCode: Int
            ) {

                Log.e(
                    TAG,
                    "BLE scan failed: $errorCode"
                )

                isScanning =
                    false

                publishStatus(
                    "SCAN_FAILED"
                )

                updateNotification(
                    "BLE scan failed"
                )
            }
        }

    // =========================================================
    // STOP BLE SCAN
    // =========================================================

    private fun stopBleScan() {

        if (!isScanning) {
            return
        }

        if (
            !hasBluetoothPermissions()
        ) {

            return
        }

        try {

            bluetoothScanner
                ?.stopScan(
                    scanCallback
                )

        } catch (
            e: SecurityException
        ) {

            Log.e(
                TAG,
                "Unable to stop BLE scan",
                e
            )
        }

        isScanning =
            false

        Log.d(
            TAG,
            "BLE scan stopped"
        )
    }

    // =========================================================
    // CONNECT ESP32
    // =========================================================

    private fun connectToEsp32(
        device: BluetoothDevice
    ) {

        if (
            !hasBluetoothPermissions()
        ) {

            return
        }

        if (
            isConnected ||
            isConnecting
        ) {

            return
        }

        isConnecting =
            true

        publishStatus(
            "CONNECTING"
        )

        Log.d(
            TAG,
            "Connecting to ESP32: " +
                    device.address
        )

        updateNotification(
            "Connecting to SOS ESP32..."
        )

        try {

            bluetoothGatt =
                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.M
                ) {

                    device.connectGatt(
                        this,
                        false,
                        gattCallback,
                        BluetoothDevice.TRANSPORT_LE
                    )

                } else {

                    device.connectGatt(
                        this,
                        false,
                        gattCallback
                    )
                }

        } catch (
            e: SecurityException
        ) {

            isConnecting =
                false

            publishStatus(
                "CONNECTION_ERROR"
            )

            Log.e(
                TAG,
                "BLE connection permission error",
                e
            )
        }
    }

    // =========================================================
    // GATT CALLBACK
    // =========================================================

    private val gattCallback =
        object : BluetoothGattCallback() {

            override fun onConnectionStateChange(
                gatt: BluetoothGatt,
                status: Int,
                newState: Int
            ) {

                super.onConnectionStateChange(
                    gatt,
                    status,
                    newState
                )

                if (
                    newState ==
                    BluetoothGatt.STATE_CONNECTED
                ) {

                    Log.d(
                        TAG,
                        "ESP32 connected"
                    )

                    isConnecting =
                        false

                    isConnected =
                        true

                    publishStatus(
                        "CONNECTED"
                    )

                    updateNotification(
                        "SOS ESP32 connected"
                    )

                    if (
                        hasBluetoothPermissions()
                    ) {

                        try {

                            gatt.discoverServices()

                        } catch (
                            e: SecurityException
                        ) {

                            Log.e(
                                TAG,
                                "Service discovery failed",
                                e
                            )
                        }
                    }

                } else if (
                    newState ==
                    BluetoothGatt.STATE_DISCONNECTED
                ) {

                    Log.d(
                        TAG,
                        "ESP32 disconnected"
                    )

                    isConnecting =
                        false

                    isConnected =
                        false

                    publishStatus(
                        "DISCONNECTED"
                    )

                    updateNotification(
                        "ESP32 disconnected. Searching..."
                    )

                    try {

                        gatt.close()

                    } catch (
                        e: Exception
                    ) {

                        Log.e(
                            TAG,
                            "Error closing GATT",
                            e
                        )
                    }

                    if (
                        bluetoothGatt ==
                        gatt
                    ) {

                        bluetoothGatt =
                            null
                    }

                    startBleScan()
                }
            }

            // =================================================
            // SERVICES DISCOVERED
            // =================================================

            override fun onServicesDiscovered(
                gatt: BluetoothGatt,
                status: Int
            ) {

                super.onServicesDiscovered(
                    gatt,
                    status
                )

                if (
                    status !=
                    BluetoothGatt.GATT_SUCCESS
                ) {

                    Log.e(
                        TAG,
                        "Service discovery failed: $status"
                    )

                    publishStatus(
                        "SERVICE_DISCOVERY_FAILED"
                    )

                    return
                }

                Log.d(
                    TAG,
                    "BLE services discovered"
                )

                val service =
                    gatt.getService(
                        SERVICE_UUID
                    )

                if (
                    service == null
                ) {

                    Log.e(
                        TAG,
                        "SOS service not found"
                    )

                    publishStatus(
                        "SERVICE_NOT_FOUND"
                    )

                    updateNotification(
                        "SOS service not found"
                    )

                    return
                }

                Log.d(
                    TAG,
                    "SOS service found"
                )

                val characteristic =
                    service.getCharacteristic(
                        CHARACTERISTIC_UUID
                    )

                if (
                    characteristic == null
                ) {

                    Log.e(
                        TAG,
                        "SOS characteristic not found"
                    )

                    publishStatus(
                        "CHARACTERISTIC_NOT_FOUND"
                    )

                    updateNotification(
                        "SOS characteristic not found"
                    )

                    return
                }

                Log.d(
                    TAG,
                    "SOS characteristic found"
                )

                enableNotifications(
                    gatt,
                    characteristic
                )
            }

            // =================================================
            // CHARACTERISTIC CHANGED
            // =================================================

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic:
                    BluetoothGattCharacteristic
            ) {

                super.onCharacteristicChanged(
                    gatt,
                    characteristic
                )

                if (
                    characteristic.uuid !=
                    CHARACTERISTIC_UUID
                ) {

                    return
                }

                val value =
                    characteristic.value

                val message =
                    String(
                        value,
                        Charsets.UTF_8
                    ).trim()

                Log.d(
                    TAG,
                    "ESP32 message received: " +
                            message
                )

                handleEsp32Message(
                    message
                )
            }
        }

    // =========================================================
    // ENABLE BLE NOTIFICATIONS
    // =========================================================

    private fun enableNotifications(
        gatt: BluetoothGatt,
        characteristic:
            BluetoothGattCharacteristic
    ) {

        if (
            !hasBluetoothPermissions()
        ) {

            return
        }

        try {

            val enabled =
                gatt.setCharacteristicNotification(
                    characteristic,
                    true
                )

            if (!enabled) {

                Log.e(
                    TAG,
                    "Failed to enable notification"
                )

                publishStatus(
                    "NOTIFICATION_FAILED"
                )

                return
            }

            val descriptor =
                characteristic.getDescriptor(
                    CLIENT_CHARACTERISTIC_CONFIG_UUID
                )

            if (
                descriptor != null
            ) {

                descriptor.value =
                    BluetoothGattDescriptor
                        .ENABLE_NOTIFICATION_VALUE

                gatt.writeDescriptor(
                    descriptor
                )

                Log.d(
                    TAG,
                    "BLE notification enabled"
                )
            }

            publishStatus(
                "MONITORING"
            )

            updateNotification(
                "SOS ESP32 monitoring active"
            )

        } catch (
            e: SecurityException
        ) {

            Log.e(
                TAG,
                "Notification permission error",
                e
            )
        }
    }

    // =========================================================
    // HANDLE ESP32 MESSAGE
    // =========================================================

    private fun handleEsp32Message(
        message: String
    ) {

        when (message) {

            ACCIDENT_MESSAGE -> {

                Log.e(
                    TAG,
                    "🚨 ACCIDENT DETECTED!"
                )

                publishStatus(
                    "ACCIDENT_DETECTED"
                )

                updateNotification(
                    "🚨 ACCIDENT DETECTED!"
                )

                val currentTime =
                    System.currentTimeMillis()

                if (
                    currentTime -
                    lastAccidentTime <
                    ACCIDENT_COOLDOWN_MS
                ) {

                    Log.w(
                        TAG,
                        "Duplicate accident ignored"
                    )

                    return
                }

                lastAccidentTime =
                    currentTime

                sendEmergencySms()
            }

            NORMAL_MESSAGE -> {

                Log.d(
                    TAG,
                    "ESP32 status: NORMAL"
                )

                publishStatus(
                    "NORMAL"
                )

                updateNotification(
                    "SOS ESP32: Normal"
                )
            }

            else -> {

                Log.d(
                    TAG,
                    "Unknown ESP32 message: " +
                            message
                )
            }
        }
    }

    // =========================================================
    // EMERGENCY SMS
    // =========================================================

    private fun sendEmergencySms() {

        Log.d(
            TAG,
            "Preparing emergency SMS..."
        )

        Thread {

            try {

                val contacts =
                    EmergencyContactStorage(
                        applicationContext
                    ).getContacts()

                if (
                    contacts.isEmpty()
                ) {

                    Log.e(
                        TAG,
                        "No emergency contacts available"
                    )

                    publishStatus(
                        "NO_CONTACTS"
                    )

                    updateNotification(
                        "SOS failed: No emergency contacts"
                    )

                    return@Thread
                }

                Log.d(
                    TAG,
                    "Emergency contacts available: " +
                            contacts.size
                )

                /*
                 * IMPORTANT:
                 *
                 * Do not immediately send the SMS.
                 *
                 * First obtain an ACTIVE location fix.
                 */
                requestFreshLocation(
                    contacts
                )

            } catch (
                e: Exception
            ) {

                Log.e(
                    TAG,
                    "Failed to prepare emergency SMS",
                    e
                )

                publishStatus(
                    "SMS_PREPARATION_FAILED"
                )

                updateNotification(
                    "SOS SMS preparation failed"
                )
            }

        }.start()
    }

    // =========================================================
    // REQUEST FRESH LOCATION
    // =========================================================

    private fun requestFreshLocation(
        contacts:
            List<EmergencyContact>
    ) {

        if (
            locationRequestInProgress
        ) {

            Log.w(
                TAG,
                "Location request already running"
            )

            return
        }

        if (
            !hasLocationPermissions()
        ) {

            Log.e(
                TAG,
                "Location permission not granted"
            )

            publishStatus(
                "LOCATION_PERMISSION_REQUIRED"
            )

            sendSmsToContacts(
                contacts,
                null
            )

            return
        }

        /*
         * Check whether location services are enabled.
         */
        if (
            !isLocationEnabled()
        ) {

            Log.e(
                TAG,
                "Phone location services are OFF"
            )

            publishStatus(
                "LOCATION_OFF"
            )

            /*
             * We cannot turn GPS on automatically.
             *
             * Try last known location.
             */
            getLastKnownLocation(
                contacts
            )

            return
        }

        Log.d(
            TAG,
            "Requesting ACTIVE HIGH ACCURACY GPS fix..."
        )

        publishStatus(
            "GETTING_LOCATION"
        )

        updateNotification(
            "🚨 Accident detected - getting GPS..."
        )

        locationRequestInProgress =
            true

        /*
         * -----------------------------------------------------
         * FIRST METHOD:
         * FusedLocationProviderClient
         * -----------------------------------------------------
         */

        try {

            fusedLocationClient
                .getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    null
                )
                .addOnSuccessListener { location ->

                    if (
                        location != null
                    ) {

                        Log.d(
                            TAG,
                            "Fresh location obtained: " +
                                    "${location.latitude}, " +
                                    "${location.longitude}"
                        )

                        finishLocationRequest()

                        sendSmsToContacts(
                            contacts,
                            location
                        )

                    } else {

                        Log.w(
                            TAG,
                            "getCurrentLocation returned null"

                        )

                        /*
                         * Fallback to active Android
                         * LocationManager GPS request.
                         */
                        requestLocationManagerFix(
                            contacts
                        )
                    }
                }
                .addOnFailureListener { exception ->

                    Log.e(
                        TAG,
                        "getCurrentLocation failed",
                        exception
                    )

                    requestLocationManagerFix(
                        contacts
                    )
                }

        } catch (
            e: SecurityException
        ) {

            Log.e(
                TAG,
                "Location permission error",
                e
            )

            finishLocationRequest()

            sendSmsToContacts(
                contacts,
                null
            )
        }
    }

    // =========================================================
    // LOCATION MANAGER ACTIVE GPS FALLBACK
    // =========================================================

    private fun requestLocationManagerFix(
        contacts:
            List<EmergencyContact>
    ) {

        if (
            !hasLocationPermissions()
        ) {

            finishLocationRequest()

            sendSmsToContacts(
                contacts,
                null
            )

            return
        }

        Log.d(
            TAG,
            "Starting LocationManager GPS request..."
        )

        try {

            val provider =
                when {

                    locationManager
                        .isProviderEnabled(
                            LocationManager.GPS_PROVIDER
                        ) -> {

                        LocationManager.GPS_PROVIDER
                    }

                    locationManager
                        .isProviderEnabled(
                            LocationManager.NETWORK_PROVIDER
                        ) -> {

                        LocationManager.NETWORK_PROVIDER
                    }

                    else -> {

                        null
                    }
                }

            if (provider == null) {

                Log.e(
                    TAG,
                    "No location provider enabled"
                )

                finishLocationRequest()

                getLastKnownLocation(
                    contacts
                )

                return
            }

            locationCallback =
                object : LocationListener {

                    override fun onLocationChanged(
                        location: Location
                    ) {

                        Log.d(
                            TAG,
                            "ACTIVE location update: " +
                                    "${location.latitude}, " +
                                    "${location.longitude}" +
                                    " accuracy=" +
                                    "${location.accuracy}m"
                        )

                        /*
                         * We received a real location
                         * update. Use it.
                         */
                        finishLocationRequest()

                        sendSmsToContacts(
                            contacts,
                            location
                        )
                    }

                    override fun onProviderEnabled(
                        provider: String
                    ) {

                        Log.d(
                            TAG,
                            "Location provider enabled: " +
                                    provider
                        )
                    }

                    override fun onProviderDisabled(
                        provider: String
                    ) {

                        Log.w(
                            TAG,
                            "Location provider disabled: " +
                                    provider
                        )
                    }

                    @Deprecated("Deprecated in Android API")
                    override fun onStatusChanged(
                        provider: String?,
                        status: Int,
                        extras: Bundle?
                    ) {
                    }
                }

            /*
             * Request location updates every 1 second.
             *
             * This is an ACTIVE location request.
             */
            locationManager.requestLocationUpdates(
                provider,
                1000L,
                0f,
                locationCallback!!,
                Looper.getMainLooper()
            )

            /*
             * Give GPS up to 20 seconds.
             */
            locationTimeoutRunnable =
                Runnable {

                    if (
                        locationRequestInProgress
                    ) {

                        Log.w(
                            TAG,
                            "GPS timeout - checking last known location"
                        )

                        finishLocationRequest()

                        getLastKnownLocation(
                            contacts
                        )
                    }
                }

            mainHandler.postDelayed(
                locationTimeoutRunnable!!,
                LOCATION_TIMEOUT_MS
            )

        } catch (
            e: SecurityException
        ) {

            Log.e(
                TAG,
                "LocationManager permission error",
                e
            )

            finishLocationRequest()

            sendSmsToContacts(
                contacts,
                null
            )

        } catch (
            e: Exception
        ) {

            Log.e(
                TAG,
                "LocationManager error",
                e
            )

            finishLocationRequest()

            getLastKnownLocation(
                contacts
            )
        }
    }

    // =========================================================
    // FINISH LOCATION REQUEST
    // =========================================================

    private fun finishLocationRequest() {

        locationRequestInProgress =
            false

        locationTimeoutRunnable
            ?.let {

                mainHandler.removeCallbacks(
                    it
                )
            }

        locationTimeoutRunnable =
            null

        stopLocationRequest()
    }

    // =========================================================
    // STOP LOCATION REQUEST
    // =========================================================

    private fun stopLocationRequest() {

        locationCallback?.let {

            try {

                if (
                    hasLocationPermissions()
                ) {

                    locationManager
                        .removeUpdates(it)
                }

            } catch (
                e: Exception
            ) {

                Log.e(
                    TAG,
                    "Failed to stop location updates",
                    e
                )
            }
        }

        locationCallback =
            null
    }

    // =========================================================
    // LAST KNOWN LOCATION
    // =========================================================

    private fun getLastKnownLocation(
        contacts:
            List<EmergencyContact>
    ) {

        if (
            !hasLocationPermissions()
        ) {

            sendSmsToContacts(
                contacts,
                null
            )

            return
        }

        Log.d(
            TAG,
            "Trying last known location..."
        )

        try {

            fusedLocationClient
                .lastLocation
                .addOnSuccessListener { location ->

                    if (
                        location != null
                    ) {

                        val age =
                            System.currentTimeMillis() -
                                    location.time

                        Log.d(
                            TAG,
                            "Last known location age: " +
                                    "$age ms"
                        )

                        if (
                            age <=
                            MAX_LOCATION_AGE_MS
                        ) {

                            Log.d(
                                TAG,
                                "Using recent last known location: " +
                                        "${location.latitude}, " +
                                        "${location.longitude}"
                            )

                        } else {

                            Log.w(
                                TAG,
                                "Last known location is old"
                            )
                        }

                        /*
                         * Even if it is older, use it rather
                         * than completely losing the location.
                         */
                        sendSmsToContacts(
                            contacts,
                            location
                        )

                    } else {

                        Log.w(
                            TAG,
                            "No last known location available"
                        )

                        sendSmsToContacts(
                            contacts,
                            null
                        )
                    }
                }
                .addOnFailureListener { exception ->

                    Log.e(
                        TAG,
                        "Failed to get last known location",
                        exception
                    )

                    sendSmsToContacts(
                        contacts,
                        null
                    )
                }

        } catch (
            e: SecurityException
        ) {

            Log.e(
                TAG,
                "Location permission error",
                e
            )

            sendSmsToContacts(
                contacts,
                null
            )
        }
    }

    // =========================================================
    // CHECK LOCATION ENABLED
    // =========================================================

    private fun isLocationEnabled():
            Boolean {

        return try {

            locationManager
                .isProviderEnabled(
                    LocationManager.GPS_PROVIDER
                ) ||
                    locationManager
                        .isProviderEnabled(
                            LocationManager.NETWORK_PROVIDER
                        )

        } catch (
            e: Exception
        ) {

            false
        }
    }

    // =========================================================
    // SEND SMS TO CONTACTS
    // =========================================================

    private fun sendSmsToContacts(
        contacts:
            List<EmergencyContact>,
        location: Location?
    ) {

        val locationUrl =
            if (
                location != null
            ) {

                "https://maps.google.com/?q=" +
                        "${location.latitude}," +
                        "${location.longitude}"

            } else {

                null
            }

        val message =
            if (
                locationUrl != null
            ) {

                "SOS ALERT!\n\n" +
                        "An accident has been detected.\n" +
                        "Please contact the driver immediately.\n\n" +
                        "Current Location:\n" +
                        locationUrl

            } else {

                "SOS ALERT!\n\n" +
                        "An accident has been detected.\n" +
                        "Please contact the driver immediately.\n\n" +
                        "Current location is unavailable."
            }

        if (
            location != null
        ) {

            Log.d(
                TAG,
                "SMS location: " +
                        "${location.latitude}, " +
                        "${location.longitude}"
            )

            publishStatus(
                "SENDING_SMS_WITH_LOCATION"
            )

        } else {

            Log.w(
                TAG,
                "Sending SMS without location"
            )

            publishStatus(
                "SENDING_SMS_NO_LOCATION"
            )
        }

        Log.d(
            TAG,
            "Sending emergency SMS..."
        )

        var successCount =
            0

        for (
            contact in contacts
        ) {

            try {

                Log.d(
                    TAG,
                    "Sending SMS to: " +
                            contact.phone
                )

                sendSms(
                    contact.phone,
                    message
                )

                successCount++

                Log.d(
                    TAG,
                    "SMS sent to " +
                            contact.phone
                )

            } catch (
                e: Exception
            ) {

                Log.e(
                    TAG,
                    "SMS failed for " +
                            contact.phone,
                    e
                )
            }
        }

        Log.d(
            TAG,
            "Emergency SMS completed. " +
                    "Success: " +
                    "$successCount/" +
                    contacts.size
        )

        if (
            successCount > 0
        ) {

            if (
                location != null
            ) {

                publishStatus(
                    "SOS_SENT_WITH_LOCATION"
                )

                updateNotification(
                    "🚨 SOS SMS sent with location"
                )

            } else {

                publishStatus(
                    "SOS_SENT_NO_LOCATION"
                )

                updateNotification(
                    "🚨 SOS SMS sent without location"
                )
            }

        } else {

            publishStatus(
                "SMS_FAILED"
            )

            updateNotification(
                "SOS SMS sending failed"
            )
        }
    }

    // =========================================================
    // SEND INDIVIDUAL SMS
    // =========================================================

    private fun sendSms(
        phone: String,
        message: String
    ) {

        val smsManager =
            SmsManager.getDefault()

        val parts =
            smsManager.divideMessage(
                message
            )

        if (
            parts.size > 1
        ) {

            smsManager
                .sendMultipartTextMessage(
                    phone,
                    null,
                    parts,
                    null,
                    null
                )

        } else {

            smsManager.sendTextMessage(
                phone,
                null,
                message,
                null,
                null
            )
        }
    }

    // =========================================================
    // BLUETOOTH PERMISSIONS
    // =========================================================

    private fun hasBluetoothPermissions():
            Boolean {

        return if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.S
        ) {

            ActivityCompat
                .checkSelfPermission(
                    this,
                    Manifest.permission
                        .BLUETOOTH_SCAN
                ) ==
                    PackageManager
                        .PERMISSION_GRANTED
                    &&
                    ActivityCompat
                        .checkSelfPermission(
                            this,
                            Manifest.permission
                                .BLUETOOTH_CONNECT
                        ) ==
                    PackageManager
                        .PERMISSION_GRANTED

        } else {

            ActivityCompat
                .checkSelfPermission(
                    this,
                    Manifest.permission
                        .ACCESS_FINE_LOCATION
                ) ==
                    PackageManager
                        .PERMISSION_GRANTED
        }
    }

    // =========================================================
    // LOCATION PERMISSIONS
    // =========================================================

    private fun hasLocationPermissions():
            Boolean {

        val fine =
            ActivityCompat
                .checkSelfPermission(
                    this,
                    Manifest.permission
                        .ACCESS_FINE_LOCATION
                ) ==
                    PackageManager
                        .PERMISSION_GRANTED

        val coarse =
            ActivityCompat
                .checkSelfPermission(
                    this,
                    Manifest.permission
                        .ACCESS_COARSE_LOCATION
                ) ==
                    PackageManager
                        .PERMISSION_GRANTED

        return fine || coarse
    }

    // =========================================================
    // NOTIFICATION CHANNEL
    // =========================================================

    private fun createNotificationChannel() {

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.O
        ) {

            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    "SOS BLE Service",
                    NotificationManager
                        .IMPORTANCE_LOW
                )

            channel.description =
                "Monitors the SOS ESP32"

            val manager =
                getSystemService(
                    NotificationManager::class.java
                )

            manager.createNotificationChannel(
                channel
            )
        }
    }

    // =========================================================
    // CREATE NOTIFICATION
    // =========================================================

    private fun createNotification(
        text: String
    ): Notification {

        return NotificationCompat
            .Builder(
                this,
                CHANNEL_ID
            )
            .setContentTitle(
                "SOS Protection Active"
            )
            .setContentText(
                text
            )
            .setSmallIcon(
                android.R.drawable
                    .ic_dialog_info
            )
            .setOngoing(true)
            .setPriority(
                NotificationCompat
                    .PRIORITY_LOW
            )
            .build()
    }

    // =========================================================
    // UPDATE NOTIFICATION
    // =========================================================

    private fun updateNotification(
        text: String
    ) {

        val manager =
            getSystemService(
                NotificationManager::class.java
            )

        manager.notify(
            NOTIFICATION_ID,
            createNotification(text)
        )
    }

    // =========================================================
    // SERVICE DESTROY
    // =========================================================

    override fun onDestroy() {

        Log.d(
            TAG,
            "SOS BLE Service destroyed"
        )

        stopBleScan()

        stopLocationRequest()

        try {

            bluetoothGatt
                ?.disconnect()

            bluetoothGatt
                ?.close()

        } catch (
            e: Exception
        ) {

            Log.e(
                TAG,
                "Error closing BLE",
                e
            )
        }

        bluetoothGatt =
            null

        isConnected =
            false

        isConnecting =
            false

        publishStatus(
            "STOPPED"
        )

        super.onDestroy()
    }

    // =========================================================
    // SERVICE BIND
    // =========================================================

    override fun onBind(
        intent: Intent?
    ): IBinder? {

        return null
    }
}