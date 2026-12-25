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
        var groupOpen = false
        var groupDigits = 0
        var sawGroup = false
        for scalar in raw.unicodeScalars {
            let digit: UInt32
            switch scalar.value {
            case 0x20, 0x2D, 0x2E, 0x00A0, 0x202F:
                continue
            case 0x28:
                guard !groupOpen else { return Draft() }
                groupOpen = true
                groupDigits = 0
                sawGroup = true
                withGroups.append(0x28)
                continue
            case 0x29:
                guard groupOpen, groupDigits > 0 else { return Draft() }
                groupOpen = false
                withGroups.append(0x29)
                continue
            case 0x2B, 0xFF0B:
                guard bytes.isEmpty, !sawGroup else { return Draft() }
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
            if groupOpen { groupDigits += 1 }
            bytes.append(ascii)
            withGroups.append(ascii)
        }
        guard digitCount > 0, !groupOpen else { return Draft() }
        // A parenthesized zero can mean an optional national prefix. Never guess which number to dial.
        if bytes.first == 0x2B && String(decoding: withGroups, as: UTF8.self).contains("(0)") {
            return Draft(requiresInternationalFormat: true)
        }
        return Draft(number: String(decoding: bytes, as: UTF8.self))
    }
    enum StorageFault: Error { case malformed }
    static func validatedStoredLines(_ stored: [SavedLine]) throws -> [SavedLine] {
        guard stored.count <= capacity else { throw StorageFault.malformed }
        var seen = Set<String>()
        var result = [SavedLine]()
        for line in stored {
            guard seen.insert(line.number).inserted, normalized(line.number) == line.number,
                  let updated = saved(result, raw: line.number, label: line.name),
                  updated.contains(line) else { throw StorageFault.malformed }
            result = updated
        }
        return result
    }
    static func validLocalAssociations(lines: [SavedLine], favorites: [String], assignments: [String:String], notes: [String:String]) -> Bool {
        let known = Set(lines.map(\.number))
        return Set(favorites).count == favorites.count && favorites.allSatisfy(known.contains)
            && assignments.allSatisfy { ["2","3","4","5","6","7","8","9"].contains($0.key) && known.contains($0.value) }
            && notes.allSatisfy { known.contains($0.key) && $0.value.count <= 2000 }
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

/// Local-only UI configuration. No system calling or messaging settings are represented here.
struct PhonePreferences: Codable, Equatable {
    enum Haptics: String, Codable, CaseIterable {
        case off = "Off"
        case soft = "Soft Tactile"
        case crisp = "Crisp"
    }
    static let maximumReplies = 12
    var quickRepliesEnabled = true
    var replies = [
        "I’ll call you back soon.",
        "I’m in a meeting. Can I call later?",
        "On my way. I’ll reach out soon.",
        "Can’t talk right now. Please text me.",
        "I’m unavailable at the moment.",
        "I’m busy. Is it urgent?"
    ]
    var haptics: Haptics = .off
    var largeKeypad = false
    var callWarningsEnabled = true

    static func validatedReply(_ raw: String) -> String? {
        let reply = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !reply.isEmpty, reply.unicodeScalars.count <= 280,
              !reply.unicodeScalars.contains(where: CharacterSet.controlCharacters.contains) else { return nil }
        return reply
    }
    var isValid: Bool {
        replies.count <= Self.maximumReplies && replies.allSatisfy { Self.validatedReply($0) == $0 }
    }
    mutating func saveReply(_ raw: String, at index: Int?) -> Bool {
        guard let reply = Self.validatedReply(raw) else { return false }
        if let index = index {
            guard replies.indices.contains(index) else { return false }
            replies[index] = reply
        } else {
            guard replies.count < Self.maximumReplies else { return false }
            replies.append(reply)
        }
        return true
    }
    mutating func moveReply(at index: Int, by offset: Int) -> Bool {
        guard replies.indices.contains(index), offset == 1 || offset == -1,
              replies.indices.contains(index + offset) else { return false }
        replies.swapAt(index, index + offset)
        return true
    }
    mutating func removeReply(at index: Int) -> Bool {
        guard replies.indices.contains(index) else { return false }
        replies.remove(at: index)
        return true
    }
}
