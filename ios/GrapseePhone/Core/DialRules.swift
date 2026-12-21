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
        let format = Set(" ()-.".utf8)
        let bytes = raw.utf8.filter { !format.contains($0) }
        let digits = bytes.dropFirst(bytes.first == 43 ? 1 : 0)
        guard (1...15).contains(digits.count), digits.allSatisfy({ (48...57).contains($0) }) else { return nil }
        return String(decoding: bytes, as: UTF8.self)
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
