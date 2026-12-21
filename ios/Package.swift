// swift-tools-version: 5.9
import PackageDescription
let package = Package(name:"PhoneCore", targets:[
    .target(name:"PhoneCore", path:"GrapseePhone/Core"),
    .testTarget(name:"PhoneCoreTests",dependencies:["PhoneCore"],path:"Tests")
])
