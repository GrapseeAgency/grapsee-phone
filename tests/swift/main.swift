import Foundation
let rawFile = try String(contentsOfFile: CommandLine.arguments[1], encoding:.utf8)
let rows = rawFile.split(separator:"\n")
for row in rows {
    let fields = row.split(separator:"\t")
    let hex=Array(fields[1].utf8)
    let bytes: [UInt8]
    if fields[1] == "-" { bytes=[] } else {
        bytes = stride(from:0,to:hex.count,by:2).map { UInt8(String(decoding:hex[$0...($0+1)],as:UTF8.self),radix:16)! }
    }
    let actual = DialRules.normalized(String(decoding:bytes,as:UTF8.self)) ?? "!"
    precondition(actual == String(fields[2]), "Mismatch: "+String(fields[0]))
}
print("iOS dial vectors: "+String(rows.count)+" passed")
