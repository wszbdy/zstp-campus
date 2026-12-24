import Foundation
import CoreBluetooth

struct WaterDevice: Identifiable, Equatable {
    let id: String
    let name: String
    var rssi: Int
}

enum WaterSession: Equatable {
    case idle
    case bluetoothOff
    case scanning([WaterDevice], finished: Bool)
    case connecting(String)
    case starting(String)
    case running(String, startedAt: Double)
    case stopping(String)
    case error(String)
}

/// Native CoreBluetooth client for the Changgong water controller (service 0xF1F0).
/// Mirrors the waterctl v2.x handshake; all callbacks are on the main queue.
final class WaterBleManager: NSObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    static let serviceUUID = CBUUID(string: "F1F0")
    static let txdUUID = CBUUID(string: "F1F1")
    static let rxdUUID = CBUUID(string: "F1F2")

    private let onState: (WaterSession) -> Void
    private var central: CBCentralManager!
    private var peripheral: CBPeripheral?
    private var txChar: CBCharacteristic?
    private var rxChar: CBCharacteristic?
    private var sessionName = ""
    private var currentState: WaterSession = .idle

    private var devices: [UUID: WaterDevice] = [:]
    private var peripherals: [UUID: CBPeripheral] = [:]
    private var scanTimeout: DispatchWorkItem?
    private var scanRequested = false

    private var pendingStart: DispatchWorkItem?
    private var responseTimeout: DispatchWorkItem?
    private var writeQueue: [[UInt8]] = []
    private var writing = false
    private var disconnectAfterWrite = false
    private var sessionStarted = false

    init(onState: @escaping (WaterSession) -> Void) {
        self.onState = onState
        super.init()
        central = CBCentralManager(delegate: self, queue: .main)
    }

    private func emit(_ state: WaterSession) {
        currentState = state
        onState(state)
    }

    // MARK: - Scanning

    func startScan() {
        disconnectCurrent()
        stopScanInternal()
        guard central.state == .poweredOn else {
            scanRequested = true
            if central.state == .unauthorized {
                emit(.error("需要蓝牙权限：请在系统设置中允许 TorchCat 使用蓝牙后重试。"))
            } else if central.state == .unsupported {
                emit(.error("此设备不支持蓝牙。"))
            } else {
                emit(.bluetoothOff)
            }
            return
        }
        scanRequested = false
        devices.removeAll()
        peripherals.removeAll()
        central.scanForPeripherals(
            withServices: nil,
            options: [CBCentralManagerScanOptionAllowDuplicatesKey: true]
        )
        emit(.scanning([], finished: false))
        let work = DispatchWorkItem { [weak self] in
            guard let self else { return }
            self.scanTimeout = nil
            if case .scanning = self.currentState { self.finishScan() }
        }
        scanTimeout = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 15, execute: work)
    }

    func stopScan() {
        if case .scanning(_, let finished) = currentState, !finished {
            finishScan()
        }
    }

    private func finishScan() {
        stopScanInternal()
        if case .scanning = currentState {
            emit(.scanning(sortedDevices(), finished: true))
        }
    }

    private func stopScanInternal() {
        scanTimeout?.cancel()
        scanTimeout = nil
        if central.state == .poweredOn {
            central.stopScan()
        }
    }

    private func sortedDevices() -> [WaterDevice] {
        devices.values.sorted { lhs, rhs in
            let lw = likelyWaterController(lhs.name)
            let rw = likelyWaterController(rhs.name)
            if lw != rw { return lw }
            return lhs.rssi > rhs.rssi
        }
    }

    private func likelyWaterController(_ name: String) -> Bool {
        if name.lowercased().contains("water") { return true }
        let suffix = String(name.suffix(5))
        return suffix.count == 5 && suffix.allSatisfy { $0.isNumber }
    }

    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        switch central.state {
        case .poweredOn:
            if scanRequested {
                scanRequested = false
                startScan()
            }
        case .poweredOff:
            switch currentState {
            case .scanning:
                scanTimeout?.cancel()
                scanTimeout = nil
                emit(.bluetoothOff)
            case .connecting, .starting, .running:
                fail("蓝牙已关闭，与水控器的连接中断")
            default:
                break
            }
        case .unauthorized:
            scanRequested = false
            emit(.error("需要蓝牙权限：请在系统设置中允许 TorchCat 使用蓝牙后重试。"))
        case .unsupported:
            emit(.error("此设备不支持蓝牙。"))
        default:
            break
        }
    }

    func centralManager(
        _ central: CBCentralManager,
        didDiscover peripheral: CBPeripheral,
        advertisementData: [String: Any],
        rssi RSSI: NSNumber
    ) {
        let name = peripheral.name ?? (advertisementData[CBAdvertisementDataLocalNameKey] as? String) ?? ""
        if name.isEmpty { return }
        let id = peripheral.identifier
        let rssi = RSSI.intValue
        if devices[id] == nil {
            devices[id] = WaterDevice(id: id.uuidString, name: name, rssi: rssi)
            peripherals[id] = peripheral
            if case .scanning = currentState {
                emit(.scanning(sortedDevices(), finished: false))
            }
        } else {
            devices[id]?.rssi = rssi
        }
    }

    // MARK: - Connection

    func connect(_ device: WaterDevice) {
        stopScanInternal()
        disconnectCurrent()
        guard let uuid = UUID(uuidString: device.id), let target = peripherals[uuid] else {
            emit(.error("设备已不在附近，请重新扫描。"))
            return
        }
        peripheral = target
        target.delegate = self
        sessionName = device.name
        disconnectAfterWrite = false
        sessionStarted = false
        emit(.connecting(device.name))
        central.connect(target, options: nil)
    }

    func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        guard peripheral == self.peripheral else { return }
        peripheral.delegate = self
        peripheral.discoverServices([Self.serviceUUID])
    }

    func centralManager(_ central: CBCentralManager, didFailToConnect peripheral: CBPeripheral, error: Error?) {
        guard peripheral == self.peripheral else { return }
        let message = error?.localizedDescription ?? "未知错误"
        disconnectCurrent()
        emit(.error("连接水控器失败：\(message)"))
    }

    func centralManager(
        _ central: CBCentralManager,
        didDisconnectPeripheral peripheral: CBPeripheral,
        error: Error?
    ) {
        guard peripheral == self.peripheral else { return }
        let previous = currentState
        let intentional: Bool
        switch previous {
        case .stopping: intentional = true
        default: intentional = disconnectAfterWrite
        }
        disconnectCurrent()
        if intentional {
            emit(.idle)
            return
        }
        switch previous {
        case .connecting, .starting, .running:
            emit(.error("与水控器的连接已断开，请重新扫描连接"))
        default:
            emit(.idle)
        }
    }

    func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        guard peripheral == self.peripheral else { return }
        if let error {
            fail("无法发现水控器服务：\(error.localizedDescription)")
            return
        }
        guard let service = peripheral.services?.first(where: { $0.uuid == Self.serviceUUID }) else {
            fail("该设备不是受支持的蓝牙水控器（未找到 0xF1F0 服务）")
            return
        }
        peripheral.discoverCharacteristics([Self.txdUUID, Self.rxdUUID], for: service)
    }

    func peripheral(
        _ peripheral: CBPeripheral,
        didDiscoverCharacteristicsFor service: CBService,
        error: Error?
    ) {
        guard peripheral == self.peripheral else { return }
        if let error {
            fail("无法读取水控器特征：\(error.localizedDescription)")
            return
        }
        let characteristics = service.characteristics ?? []
        txChar = characteristics.first { $0.uuid == Self.txdUUID }
        rxChar = characteristics.first { $0.uuid == Self.rxdUUID }
        guard let rx = rxChar, txChar != nil else {
            fail("该设备不是受支持的蓝牙水控器（缺少 0xF1F1 / 0xF1F2）")
            return
        }
        peripheral.setNotifyValue(true, for: rx)
    }

    func peripheral(
        _ peripheral: CBPeripheral,
        didUpdateNotificationStateFor characteristic: CBCharacteristic,
        error: Error?
    ) {
        guard peripheral == self.peripheral, characteristic.uuid == Self.rxdUUID else { return }
        if let error {
            fail("无法开启水控器数据通知：\(error.localizedDescription)")
            return
        }
        guard characteristic.isNotifying else { return }
        if case .starting = currentState { return }
        emit(.starting(sessionName))
        enqueueWrite(WaterProtocol.startPrologue)
        scheduleTimeout()
    }

    // MARK: - Writes

    private func enqueueWrite(_ bytes: [UInt8]) {
        writeQueue.append(bytes)
        drainWrites()
    }

    private func drainWrites() {
        guard !writing, let peripheral, let tx = txChar, !writeQueue.isEmpty else { return }
        let next = writeQueue.removeFirst()
        writing = true
        peripheral.writeValue(Data(next), for: tx, type: .withResponse)
    }

    func peripheral(
        _ peripheral: CBPeripheral,
        didWriteValueFor characteristic: CBCharacteristic,
        error: Error?
    ) {
        guard peripheral == self.peripheral else { return }
        writing = false
        if let error {
            fail("写入水控器指令失败：\(error.localizedDescription)")
            return
        }
        if disconnectAfterWrite {
            finishDisconnect()
            return
        }
        drainWrites()
    }

    func peripheral(
        _ peripheral: CBPeripheral,
        didUpdateValueFor characteristic: CBCharacteristic,
        error: Error?
    ) {
        guard peripheral == self.peripheral, characteristic.uuid == Self.rxdUUID else { return }
        if let error {
            fail("读取水控器数据失败：\(error.localizedDescription)")
            return
        }
        guard let data = characteristic.value else { return }
        handleRxd([UInt8](data))
    }

    // MARK: - Protocol handling

    private func handleRxd(_ bytes: [UInt8]) {
        switch WaterProtocol.interpretRxd(bytes) {
        case .ignore, .unknown:
            break
        case .sendStartEpilogueOld:
            cancelPendingStart()
            let work = DispatchWorkItem { [weak self] in
                guard let self else { return }
                self.pendingStart = nil
                self.enqueueWrite(WaterProtocol.makeStartEpilogue(deviceName: self.sessionName))
            }
            pendingStart = work
            DispatchQueue.main.asyncAfter(deadline: .now() + WaterProtocol.startEpilogueDelay, execute: work)
        case .sendUnlockResponse(let payload):
            cancelPendingStart()
            enqueueWrite(WaterProtocol.makeUnlockResponse(unlockRequest: payload, deviceName: sessionName))
        case .sendStartEpilogueNew:
            cancelPendingStart()
            enqueueWrite(WaterProtocol.makeStartEpilogue(deviceName: sessionName, keyAuth: true))
        case .keyAuthFailed:
            fail("水控器拒绝启动（密钥校验失败）。请不要反复重试，多次失败可能造成水控器锁定，断电等待约一小时可恢复。")
        case .sendStartEpilogueNewAndUnknown:
            cancelPendingStart()
            enqueueWrite(WaterProtocol.makeStartEpilogue(deviceName: sessionName, keyAuth: true))
        case .started:
            cancelTimeout()
            if !sessionStarted {
                sessionStarted = true
                emit(.running(sessionName, startedAt: Date().timeIntervalSince1970))
            }
        case .endAndDisconnect:
            cancelPendingStart()
            cancelTimeout()
            if !disconnectAfterWrite {
                disconnectAfterWrite = true
                enqueueWrite(WaterProtocol.endEpilogue)
            }
        case .sendBaAck:
            enqueueWrite(WaterProtocol.baAck)
        case .sendOfflineBombFix:
            enqueueWrite(WaterProtocol.offlineBombFix)
        case .refused:
            fail("水控器拒绝启动。当前水控器可能不受支持，请不要重试；多次失败可能造成水控器锁定，断电等待约一小时可恢复。")
        }
    }

    func endSession() {
        if case .running = currentState {} else { return }
        emit(.stopping(sessionName))
        cancelPendingStart()
        cancelTimeout()
        enqueueWrite(WaterProtocol.endPrologue)
        scheduleTimeout()
    }

    func close() {
        stopScanInternal()
        disconnectCurrent()
    }

    private func scheduleTimeout() {
        if responseTimeout != nil { return }
        let work = DispatchWorkItem { [weak self] in
            guard let self else { return }
            self.responseTimeout = nil
            self.fail("等待水控器响应超时，请确认手机靠近水控器后重试")
        }
        responseTimeout = work
        DispatchQueue.main.asyncAfter(deadline: .now() + WaterProtocol.responseTimeout, execute: work)
    }

    private func cancelTimeout() {
        responseTimeout?.cancel()
        responseTimeout = nil
    }

    private func cancelPendingStart() {
        pendingStart?.cancel()
        pendingStart = nil
    }

    private func disconnectCurrent() {
        cancelPendingStart()
        cancelTimeout()
        writeQueue.removeAll()
        writing = false
        disconnectAfterWrite = false
        sessionStarted = false
        txChar = nil
        rxChar = nil
        if let peripheral {
            peripheral.delegate = nil
            self.peripheral = nil
            central.cancelPeripheralConnection(peripheral)
        }
    }

    private func finishDisconnect() {
        disconnectCurrent()
        emit(.idle)
    }

    private func fail(_ message: String) {
        cancelPendingStart()
        cancelTimeout()
        disconnectCurrent()
        emit(.error(message))
    }
}
