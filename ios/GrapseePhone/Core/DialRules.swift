import Foundation

struct SavedLine: Codable, Equatable, Identifiable {
    let number: String
    let name: String
    var id: String { number }
}

enum DialRules {
    struct Draft {
        var number: String? = nil
        var requiresInternationalFormat = false
    }

    static let capacity = 50

    static func normalized(_ raw: String) -> String? { inspect(raw).number }

    static func inspect(_ raw: String) -> Draft {
        guard raw.utf16.count <= 80 else { return Draft() }
        var bytes = [UInt8]()
        var withGroups = [UInt8]()
        var digitCount = 0
        for scalar in raw.unicodeScalars {
            let digit: UInt32
            switch scalar.value {
            case 0x20, 0x2D, 0x2E, 0x00A0, 0x202F:
                continue
            case 0x28, 0x29:
                withGroups.append(UInt8(scalar.value))
                continue
            case 0x2B, 0xFF0B:
                guard bytes.isEmpty else { return Draft() }
                bytes.append(0x2B)
                continue
            // Match the Kotlin allowlist; general Unicode numeric forms are not dial digits.
            case 0x30...0x39: digit = scalar.value - 0x30
            case 0x0660...0x0669: digit = scalar.value - 0x0660
            case 0x06F0...0x06F9: digit = scalar.value - 0x06F0
            case 0x09E6...0x09EF: digit = scalar.value - 0x09E6
            case 0xFF10...0xFF19: digit = scalar.value - 0xFF10
            default: return Draft()
            }
            digitCount += 1
            guard digitCount <= 15 else { return Draft() }
            let ascii = UInt8(0x30 + digit)
            bytes.append(ascii)
            withGroups.append(ascii)
        }
        guard digitCount > 0 else { return Draft() }
        // A parenthesized zero can mean an optional national prefix. Never guess which number to dial.
        if bytes.first == 0x2B && String(decoding: withGroups, as: UTF8.self).contains("(0)") {
            return Draft(requiresInternationalFormat: true)
        }
        return Draft(number: String(decoding: bytes, as: UTF8.self))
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
