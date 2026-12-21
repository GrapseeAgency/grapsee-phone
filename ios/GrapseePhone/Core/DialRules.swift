import Foundation

struct SavedLine: Codable, Equatable, Identifiable {
    let number: String
    let name: String
    var id: String { number }
}

enum DialRules {
    static let capacity = 50

    static func normalized(_ raw: String) -> String? {
        guard raw.utf16.count <= 80 else { return nil }
        var bytes = [UInt8]()
        var digitCount = 0
        for scalar in raw.unicodeScalars {
            let digit: UInt32
            switch scalar.value {
            case 0x20, 0x28, 0x29, 0x2D, 0x2E, 0x00A0, 0x202F:
                continue
            case 0x2B, 0xFF0B:
                guard bytes.isEmpty else { return nil }
                bytes.append(0x2B)
                continue
            // Match the Kotlin allowlist; general Unicode numeric forms are not dial digits.
            case 0x30...0x39: digit = scalar.value - 0x30
            case 0x0660...0x0669: digit = scalar.value - 0x0660
            case 0x06F0...0x06F9: digit = scalar.value - 0x06F0
            case 0x09E6...0x09EF: digit = scalar.value - 0x09E6
            case 0xFF10...0xFF19: digit = scalar.value - 0xFF10
            default: return nil
            }
            digitCount += 1
            guard digitCount <= 15 else { return nil }
            bytes.append(UInt8(0x30 + digit))
        }
        return digitCount == 0 ? nil : String(decoding: bytes, as: UTF8.self)
    }
    static func saved(_ current: [SavedLine], raw: String, label: String) -> [SavedLine]? {
        guard let number = normalized(raw) else { return nil }
        let name = label.trimmingCharacters(in: .whitespacesAndNewlines)
        guard (1...40).contains(name.unicodeScalars.count), !name.unicodeScalars.contains(where: CharacterSet.controlCharacters.contains),
              current.contains(where: { $0.number == number }) || current.count < capacity else { return nil }
        let changed = current.filter { $0.number != number } + [SavedLine(number: number, name: name)]
        return changed.sorted {
            let lhs = $0.name.lowercased(), rhs = $1.name.lowercased()
            return lhs == rhs ? $0.number < $1.number : lhs < rhs
        }
    }
}
