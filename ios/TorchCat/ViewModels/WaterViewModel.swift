import Foundation
import Combine

/// Owns the BLE water controller session for the Life tab.
@MainActor
final class WaterViewModel: ObservableObject {
    @Published var state: WaterSession = .idle

    private lazy var manager: WaterBleManager = WaterBleManager { [weak self] state in
        self?.state = state
    }

    func startScan() {
        manager.startScan()
    }

    func stopScan() {
        manager.stopScan()
    }

    func connect(_ device: WaterDevice) {
        manager.connect(device)
    }

    func endSession() {
        manager.endSession()
    }

    func close() {
        manager.close()
    }
}
