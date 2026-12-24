import Foundation

enum LineStore {
    enum Fault: Error { case malformed }
    private static func file() throws -> URL {
        let fm = FileManager.default
        let support = try fm.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
        var directory = support.appendingPathComponent("GrapseePhone", isDirectory: true)
        try fm.createDirectory(at: directory, withIntermediateDirectories: true)
        var resource = URLResourceValues()
        resource.isExcludedFromBackup = true
        try directory.setResourceValues(resource)
        return directory.appendingPathComponent("saved-v1.json")
    }
    static func read() throws -> [SavedLine] {
        let url = try file()
        let data: Data
        do { data = try Data(contentsOf: url) }
        catch let e as NSError where e.domain == NSCocoaErrorDomain && e.code == NSFileReadNoSuchFileError { return [] }
        let stored = try JSONDecoder().decode([SavedLine].self, from: data)
        guard stored.count <= DialRules.capacity else { throw Fault.malformed }
        var lines = [SavedLine]()
        for line in stored {
            guard let next = DialRules.saved(lines, raw: line.number, label: line.name) else { throw Fault.malformed }
            lines = next
        }
        return lines
    }
    private static func localDetailsFile() throws -> URL {
        try file().deletingLastPathComponent().appendingPathComponent("local-details-v1.json")
    }
    static func readLocalDetails() throws -> Data? {
        let location = try localDetailsFile()
        do { return try Data(contentsOf: location) }
        catch let e as NSError where e.domain == NSCocoaErrorDomain && e.code == NSFileReadNoSuchFileError { return nil }
    }
    static func writeLocalDetails(_ data: Data) throws {
        try data.write(to: localDetailsFile(), options: [.atomic, .completeFileProtection])
    }
    static func write(_ lines: [SavedLine]) throws {
        try JSONEncoder().encode(lines).write(to: file(), options: [.atomic, .completeFileProtection])
    }
}
