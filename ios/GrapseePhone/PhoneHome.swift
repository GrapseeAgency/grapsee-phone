import SwiftUI
import UIKit

struct PhoneHome: View {
    @State private var tab = 2
    @Environment(\.colorScheme) private var scheme
    private var previewMode: Bool {
        #if DEBUG && targetEnvironment(simulator)
        return ProcessInfo.processInfo.arguments.contains("--synthetic-home-ui")
        #else
        return false
        #endif
    }
    private var palette: HomePalette { HomePalette(dark: scheme == .dark) }
    @State private var number = ""
    @State private var lines = [SavedLine]()
    @State private var canSave = false
    @State private var chosen = ""
    @State private var label = ""
    @State private var notice = ""
    @State private var draftFeedback: String?
    @State private var confirmDial = false
    @State private var confirmRemove = false
    @State private var editing = false
    @FocusState private var editingNumber: Bool
    @Environment(\.openURL) private var openURL
    private var tint: Color { palette.blue }
    private let rows = [["1","2","3"],["4","5","6"],["7","8","9"],["+","0","⌫"]]
    private let legends = ["2":"ABC","3":"DEF","4":"GHI","5":"JKL","6":"MNO","7":"PQRS","8":"TUV","9":"WXYZ","+":"PREFIX","⌫":"DELETE"]
    private var draft: DialRules.Draft { DialRules.inspect(number) }
    private var normalized: String? { draft.number }

    var body: some View {
        VStack(spacing: 0) {
            Group {
            if tab == 2 {
                PhoneReferenceHome(lines: lines, preview: previewMode, palette: palette,
                    openKeypad: { tab = 0 },
                    openSaved: { tab = 1 },
                    useNumber: { n in number = n; draftFeedback = nil; tab = 0 })
            } else if tab == 0 {
            NavigationStack {
                ScrollView {
                    VStack(alignment:.leading,spacing:14) {
                        overline
                        TextField("Phone number", text: Binding(get: { number }, set: {
                            number = $0
                            draftFeedback = nil
                        }))
                            .keyboardType(.phonePad).focused($editingNumber)
                            .font(.title2.monospacedDigit()).textFieldStyle(.roundedBorder)
                            .accessibilityLabel("Phone number")
                        Text(draftFeedback ?? keypadHint)
                            .font(.footnote).foregroundStyle(.secondary)
                            .accessibilityIdentifier("numberDraftStatus")
                        ForEach(rows,id:\.self) { row in
                            HStack(spacing:10) {
                                ForEach(row,id:\.self) { key in
                                    Button {
                                        editingNumber = false
                                        draftFeedback = nil
                                        if key == "⌫" {
                                            if !number.isEmpty {
                                                number.removeLast()
                                                if number.isEmpty { reportDraftFeedback("Phone number cleared.") }
                                            }
                                        } else { number += key }
                                    } label: {
                                        VStack(spacing:0) {
                                            Text(key).font(.title2.weight(.medium))
                                            if let letters=legends[key] { Text(letters).font(.caption2.weight(.medium)) }
                                        }.frame(maxWidth:.infinity,minHeight:60)
                                        .background(tint.opacity(0.12),in:RoundedRectangle(cornerRadius:16))
                                    }.buttonStyle(.plain)
                                     .accessibilityLabel(key == "⌫" ? "Delete last character" : (key == "+" ? "International prefix plus" : key))
                                     .accessibilityHint(key == "+" ? "Adds a plus sign before the country code" : "")
                                     .disabled(key == "⌫" ? number.isEmpty : (key == "+" ? !number.isEmpty : number.utf16.count >= 80))
                                }
                            }
                        }
                        Button {
                            editingNumber=false
                            if !previewMode, let n=normalized { chosen=n; draftFeedback=nil; confirmDial=true }
                        } label: {
                            Label("Continue to phone",systemImage:"phone.fill").frame(maxWidth:.infinity,minHeight:42)
                        }.buttonStyle(.borderedProminent).disabled(normalized == nil || previewMode)
                        HStack {
                            Button("Save number") {
                                guard let n=normalized else { return }
                                chosen=n; label=lines.first(where: { $0.number == n })?.name ?? ""; editing=true
                            }.disabled(normalized == nil || !canSave)
                            Spacer()
                            Button("Clear number") {
                                number = ""
                                reportDraftFeedback("Phone number cleared.")
                            }.disabled(number.isEmpty)
                        }.buttonStyle(.bordered)
                    }.padding()
                }.navigationTitle("Keypad")
                 .toolbar { ToolbarItemGroup(placement:.keyboard) { Spacer(); Button("Done") { editingNumber = false } } }
            }
            } else {
            NavigationStack {
                List {
                    Section { Text("Numbers you choose to keep here. Your device contacts are never imported.").foregroundStyle(.secondary) }
                    if lines.isEmpty && canSave {
                        Section("Your list") {
                            Text("No saved numbers yet").font(.headline)
                            Text("Enter a number on the keypad, then give it a name.")
                            Button("Open keypad") { tab=0 }
                        }
                    }
                    ForEach(lines) { line in
                        VStack(alignment:.leading,spacing:4) {
                            Text(line.name).font(.headline)
                            Text(line.number).font(.body.monospacedDigit())
                            HStack {
                                Button("Use number") { number=line.number; draftFeedback=nil; tab=0 }
                                Spacer()
                                Button("Remove",role:.destructive) { chosen=line.number; confirmRemove=true }
                            }.buttonStyle(.borderless).padding(.vertical,8)
                        }.padding(.vertical,4)
                    }
                }.navigationTitle("Saved numbers")
            }
            }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            if !editingNumber {
                HStack(spacing: 0) {
                    homeTab("Home", "house.fill", 2)
                    homeTab("Contacts", "person.2.fill", 1)
                    homeTab("Keypad", "circle.grid.3x3.fill", 0)
                }
                .padding(.top, 10)
                .padding(.bottom, 5)
                .background(palette.background)
                .overlay(alignment: .top) { Rectangle().fill(palette.border).frame(height: 1) }
            }
        }.background(palette.background.ignoresSafeArea()).tint(tint)
        .onChange(of: tab) { _ in draftFeedback = nil }
        .task {
            #if DEBUG && targetEnvironment(simulator)
            if PhoneHandoffFixture.isEnabled { tab = 0; lines = []; canSave = false; return }
            if previewMode { lines = []; canSave = false; return }
            #endif
            do { lines=try LineStore.read(); canSave=true } catch { canSave=false; notice="Saved numbers could not be loaded. The stored list has not been changed." } }
        .confirmationDialog("Continue with "+chosen+"?",isPresented:$confirmDial,titleVisibility:.visible) {
            Button("Open phone app") {
                guard !previewMode, let n=DialRules.normalized(chosen), let url=URL(string:"tel:"+n) else { return }
                openURL(url) { accepted in
                    if !accepted { notice = "The phone handoff was declined or is unavailable." }
                }
            }
            Button("Cancel",role:.cancel) {
                reportDraftFeedback("Handoff canceled. Your number is still on the keypad.")
            }
        } message: { Text("Grapsee Phone does not place calls. Your device handles the next step.") }
        .alert("Remove saved number?",isPresented:$confirmRemove) {
            Button("Remove",role:.destructive) { persist(lines.filter { $0.number != chosen }) }
            Button("Cancel",role:.cancel) {}
        } message: { Text(chosen+" will be removed from this app only.") }
        .alert("Grapsee Phone",isPresented:Binding(get:{!notice.isEmpty},set:{ if !$0 { notice="" } })) {
            Button("OK") { notice="" }
        } message: { Text(notice) }
        .sheet(isPresented:$editing) {
            NavigationStack {
                Form {
                    Section("Number") { Text(chosen).font(.body.monospacedDigit()) }
                    Section { TextField("Name",text:$label) } footer: {
                        Text(lines.count>=DialRules.capacity && !lines.contains(where:{$0.number==chosen}) ? "Your list is full. Remove a number first." : "Up to 40 characters. Saving again updates the name.")
                    }
                }.navigationTitle("Save number").toolbar {
                    ToolbarItem(placement:.cancellationAction) { Button("Cancel") { editing=false } }
                    ToolbarItem(placement:.confirmationAction) {
                        Button("Save") { if let next=DialRules.saved(lines,raw:chosen,label:label) { editing=false; persist(next) } }
                            .disabled(DialRules.saved(lines,raw:chosen,label:label) == nil)
                    }
                }
            }.presentationDetents([.medium,.large])
        }
    }
    private func homeTab(_ title: String, _ icon: String, _ index: Int) -> some View {
        Button {
            editingNumber = false
            tab = index
        } label: {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 22, weight: .medium))
                    .accessibilityHidden(true)
                Text(title).font(.caption.weight(tab == index ? .semibold : .regular))
            }
            .foregroundStyle(tab == index ? palette.blue : palette.muted)
            .frame(maxWidth: .infinity, minHeight: 54)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(tab == index ? [.isSelected] : [])
    }

    private var keypadHint: String {
        if draft.requiresInternationalFormat {
            return "Check the (0). Enter the international number exactly as it should be dialed."
        }
        if !number.isEmpty && normalized == nil { return "Use 1–15 digits. Put + before the country code." }
        return "Type, paste, or use the keypad. Start international numbers with + and the country code."
    }

    private func reportDraftFeedback(_ message: String) {
        draftFeedback = message
        // Don't speak the number, and don't interrupt every keypad tap.
        if UIAccessibility.isVoiceOverRunning {
            UIAccessibility.post(notification: .announcement, argument: message)
        }
    }

    private var overline: some View { Text("GRAPSEE  /  PHONE").font(.caption.weight(.semibold)).tracking(2).foregroundStyle(tint) }
    private func persist(_ next:[SavedLine]) {
        guard canSave else { return }
        do { try LineStore.write(next); lines=next }
        catch { notice="Could not save the change. Try again." }
    }
}

// Shared tactile Home surfaces. All colors derive from the same active appearance.
private struct HomePalette {
    let dark: Bool
    private func color(_ light: UInt32, _ night: UInt32) -> Color {
        let rgb = dark ? night : light
        return Color(red: Double((rgb >> 16) & 255) / 255,
                     green: Double((rgb >> 8) & 255) / 255,
                     blue: Double(rgb & 255) / 255)
    }
    var background: Color { color(0xF5F3EE, 0x17191D) }
    var surface: Color { color(0xFCFBF7, 0x1E222A) }
    var inset: Color { color(0xEDE9E0, 0x2A303A) }
    var border: Color { color(0xD9D5CB, 0x404854) }
    var ink: Color { color(0x151B28, 0xF3F5FA) }
    var muted: Color { color(0x605C52, 0xB9C2D0) }
    var blue: Color { color(0x2860D9, 0x77A7FF) }
    var buttonBlue: Color { color(0x2860D9, 0x285ABB) }
    var shadow: Color { .black.opacity(dark ? 0.25 : 0.055) }
}

private struct PhoneReferenceHome: View {
    let lines: [SavedLine]
    let preview: Bool
    let palette: HomePalette
    let openKeypad: () -> Void
    let openSaved: () -> Void
    let useNumber: (String) -> Void
    @State private var filter = "All"
    @State private var search = ""
    @State private var expanded = true
    @State private var panel: String?
    @FocusState private var searching: Bool
    private let categories = ["All", "Missed", "Contacts", "Non-spam", "Spam", "Voicemail"]

    private struct Sample: Identifiable {
        let id: Int
        let title: String
        let initials: String
        let subtitle: String
        let direction: String
        let spam: Bool
    }
    // Only reserved fictional numbers. No reference portraits or contact details.
    private var samples: [Sample] {
        #if DEBUG && targetEnvironment(simulator)
        guard preview else { return [] }
        return [
            Sample(id: 0, title: "+1 202 555-0100", initials: "01", subtitle: "Wed 11:39 AM", direction: "arrow.down.left", spam: false),
            Sample(id: 1, title: "+1 202 555-0101", initials: "+1", subtitle: "Sun 1:39 PM", direction: "arrow.down.left", spam: false),
            Sample(id: 2, title: "+1 202 555-0102", initials: "+1", subtitle: "Sun 1:38 PM", direction: "arrow.down.left", spam: false),
            Sample(id: 3, title: "Alex (2)", initials: "A", subtitle: "Sun 12:10 PM", direction: "arrow.up.right", spam: false),
            Sample(id: 4, title: "+1 202 555-0103", initials: "!", subtitle: "Spam · Sat 4:57 PM", direction: "arrow.down.left", spam: true)
        ]
        #else
        return []
        #endif
    }
    private var favorites: [SavedLine] {
        #if DEBUG && targetEnvironment(simulator)
        if preview { return ["Alex", "Morgan", "Jamie Reed", "Taylor"].enumerated().map {
            SavedLine(number: "+1202555010\($0.offset)", name: $0.element)
        } }
        #endif
        return lines
    }
    private var matched: [SavedLine] {
        let query = search.trimmingCharacters(in: .whitespacesAndNewlines)
        return query.isEmpty ? favorites : favorites.filter {
            $0.name.localizedCaseInsensitiveContains(query) || $0.number.contains(query)
        }
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollView {
                VStack(alignment: .leading, spacing: 15) {
                    searchBar
                    filters
                    favoritesCard.padding(.horizontal, 15)
                    if preview && filter != "Contacts" { previewRows }
                    else if filter == "Contacts" || !search.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        savedResults
                    } else {
                        emptyHistory
                    }
                }.padding(.top, 19).padding(.bottom, 86)
            }
            Button {
                searching = false
                openKeypad()
            } label: {
                Image(systemName: "circle.grid.3x3.fill")
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(width: 52, height: 52)
                    .background(palette.buttonBlue, in: Circle())
                    .shadow(color: .black.opacity(0.2), radius: 7, x: 0, y: 4)
            }.buttonStyle(.plain).accessibilityLabel("Open keypad")
                .padding(.trailing, 15).padding(.bottom, 14)
        }
        .background(palette.background)
        .overlay {
            if let active = panel {
                ZStack {
                    Color.black.opacity(0.40).ignoresSafeArea()
                        .onTapGesture { panel = nil }
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 14) {
                        Text(active).font(.title3.weight(.semibold)).foregroundStyle(palette.ink)
                        if active == "Phone menu" {
                            panelAction("Saved numbers", "person.2.fill") { panel = nil; openSaved() }
                            panelAction("Keypad", "circle.grid.3x3.fill") { panel = nil; openKeypad() }
                        } else if active == "Profile" {
                            Text("Local-first").font(.subheadline.weight(.semibold)).foregroundStyle(palette.blue)
                            Text("No account is required. Your saved numbers remain on this device, separate from system contacts.")
                                .font(.body).foregroundStyle(palette.muted)
                            Text("Calling readiness: system phone handoff only. This build is not an iPhone default dialer and does not read call history.")
                                .font(.footnote).foregroundStyle(palette.muted)
                        } else {
                            Text("Voice search is not available in this version. Enter a name or number in the search field.")
                                .font(.body).foregroundStyle(palette.muted)
                        }
                        Divider()
                        Button("Close") { panel = nil }.font(.body.weight(.semibold))
                            .frame(maxWidth: .infinity, minHeight: 44).foregroundStyle(palette.blue)
                    }
                    .padding(20).background(palette.surface, in: RoundedRectangle(cornerRadius: 22))
                    .overlay { RoundedRectangle(cornerRadius: 22).strokeBorder(palette.border) }
                    .padding(24)

                }
            }
        }
    }
    private func panelAction(_ title: String, _ icon: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Image(systemName: icon).foregroundStyle(palette.blue)
                Text(title).foregroundStyle(palette.ink)
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(palette.muted)
            }.padding(12).frame(minHeight: 44)
                .background(palette.inset, in: RoundedRectangle(cornerRadius: 13))
        }.buttonStyle(.plain)
    }

    private var searchBar: some View {
        HStack(spacing: 4) {
            Button { searching = false; panel = "Phone menu" } label: {
                Image(systemName: "line.3.horizontal").font(.system(size: 18, weight: .semibold))
                    .frame(minWidth: 44, minHeight: 44)
            }.accessibilityLabel("Phone menu")
            TextField("Search contacts & call log...", text: $search)
                .font(.subheadline).foregroundStyle(palette.ink)
                .focused($searching)
                .accessibilityLabel("Search locally saved numbers")
            if !search.isEmpty {
                Button { search = "" } label: { Image(systemName: "xmark.circle.fill") }
                    .accessibilityLabel("Clear search")
            }
            Button { searching = false; panel = "Voice search" } label: {
                Image(systemName: "mic.fill").font(.system(size: 18)).frame(minWidth: 44, minHeight: 44)
            }.accessibilityLabel("Voice search availability")
            Button { searching = false; panel = "Profile" } label: {
                Image(systemName: "person.crop.circle.fill").font(.system(size: 27))
                    .foregroundStyle(palette.muted).frame(minWidth: 44, minHeight: 44)
            }.accessibilityLabel("Profile")
        }.buttonStyle(.plain).foregroundStyle(palette.muted).padding(.horizontal, 12)
            .padding(.vertical, 1)
            .background(palette.surface, in: Capsule())
            .overlay { Capsule().strokeBorder(palette.border) }
            .shadow(color: palette.shadow, radius: 3, x: 0, y: 2)
            .padding(.horizontal, 15)
    }
    private var filters: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(categories, id: \.self) { item in
                    Button {
                        filter = item
                        searching = false
                    } label: {
                        HStack(spacing: 4) {
                            if item == "Spam" {
                                Image(systemName: "exclamationmark.octagon.fill").font(.caption2)
                            }
                            Text(preview && item == "Missed" ? "Missed [3]" : item)
                                .font(.subheadline.weight(.medium))
                        }
                        .padding(.horizontal, 9).padding(.vertical, 7)
                        .foregroundStyle(filter == item ? Color.white : palette.ink)
                        .background(filter == item ? palette.buttonBlue : palette.inset,
                                    in: RoundedRectangle(cornerRadius: 8))
                        .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(filter == item ? palette.buttonBlue : palette.border) }
                        .frame(minHeight: 44)
                    }.buttonStyle(.plain)
                        .accessibilityAddTraits(filter == item ? [.isSelected] : [])
                }
            }.padding(.horizontal, 15)
        }
    }
    private var favoritesCard: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack {
                Button { expanded.toggle() } label: {
                    HStack(spacing: 6) {
                        Text("Favorites").font(.subheadline.weight(.medium))
                        Image(systemName: expanded ? "chevron.down" : "chevron.right").font(.caption)
                    }.frame(minHeight: 30)
                }.accessibilityValue(expanded ? "Expanded" : "Collapsed")
                Spacer()
                Button {
                    if !preview { openKeypad() }
                } label: { Label("Add", systemImage: "plus").font(.subheadline) }
                    .frame(minHeight: 44).disabled(preview)
            }.foregroundStyle(palette.muted).buttonStyle(.plain)
            if expanded {
                if matched.isEmpty {
                    Text(search.isEmpty ? "Save a number to keep it close at hand." : "No matching saved numbers.")
                        .font(.footnote).foregroundStyle(palette.muted).padding(.bottom, 6)
                } else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 16) {
                            ForEach(matched) { line in
                                Button {
                                    if !preview { useNumber(line.number) }
                                } label: {
                                    HStack(spacing: 6) {
                                        initial(String(line.name.prefix(1)), colored: true, size: 22)
                                        Text(line.name).font(.subheadline).foregroundStyle(palette.ink)
                                    }.frame(minHeight: 27)
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("Prepare \(line.name)'s number")
                                .disabled(preview)
                            }
                        }
                    }
                }
            }
        }.padding(.horizontal, 14).padding(.vertical, 10).card(palette)
    }
    private var savedResults: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text("Saved numbers").font(.subheadline.weight(.medium))
                .foregroundStyle(palette.muted).padding(.leading, 14)
            if matched.isEmpty {
                Text("No matching saved numbers.").font(.subheadline).foregroundStyle(palette.muted)
                    .padding(16).frame(maxWidth: .infinity, alignment: .leading).card(palette)
            }
            ForEach(matched) { line in
                Button { if !preview { useNumber(line.number) } } label: {
                    HStack(spacing: 14) {
                        initial(String(line.name.prefix(1)), colored: true, size: 36)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(line.name).font(.headline).foregroundStyle(palette.ink)
                            Text(line.number).font(.subheadline).foregroundStyle(palette.muted)
                        }
                        Spacer()
                        phoneBadge
                    }.padding(14).card(palette)
                }.buttonStyle(.plain).disabled(preview)
            }
        }.padding(.horizontal, 15)
    }
    private var emptyHistory: some View {
        VStack(alignment: .leading, spacing: 9) {
            Text(filter == "All" ? "Recent calls" : filter)
                .font(.subheadline.weight(.medium)).foregroundStyle(palette.muted)
                .padding(.leading, 14)
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Image(systemName: filter == "Voicemail" ? "recordingtape" : "clock.arrow.circlepath")
                        .font(.title3).foregroundStyle(palette.blue)
                    Text(filter == "All" ? "Call history unavailable" : "\(filter) unavailable")
                        .font(.headline).foregroundStyle(palette.ink)
                }
                Text("Grapsee Phone prepares numbers for your device's phone app. It does not read system call history, voicemail or spam records.")
                    .font(.subheadline).foregroundStyle(palette.muted)
                Button("Open keypad", action: openKeypad)
                    .font(.subheadline.weight(.semibold)).foregroundStyle(palette.blue)
                    .frame(minHeight: 44)
            }.padding(15).frame(maxWidth: .infinity, alignment: .leading).card(palette)
        }.padding(.horizontal, 15)
    }
    private var previewRows: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("Design preview · fictional calls").font(.caption).foregroundStyle(palette.muted)
                .padding(.leading, 14)
            ForEach(samples.filter { sample in
                (filter == "All" || (filter == "Spam" && sample.spam) || (filter == "Non-spam" && !sample.spam) || (filter == "Missed" && sample.id < 3)) &&
                (search.isEmpty || sample.title.localizedCaseInsensitiveContains(search))
            }) { sample in
                if sample.id == 0 || sample.id == 1 {
                    Text(sample.id == 0 ? "Yesterday" : "Older").font(.subheadline.weight(.medium))
                        .foregroundStyle(palette.muted).padding(.leading, 14).padding(.top, 12).padding(.bottom, 6)
                }
                HStack(alignment: .top, spacing: 14) {
                    initial(sample.initials, colored: sample.id == 3, size: 36)
                    VStack(alignment: .leading, spacing: 5) {
                        Text(sample.title).font(.headline).foregroundStyle(palette.ink)
                        HStack(spacing: 8) {
                            Image(systemName: sample.direction).font(.footnote.weight(.semibold))
                                .foregroundStyle(sample.spam ? Color.red : palette.muted)
                            Text(sample.subtitle).font(.subheadline).foregroundStyle(palette.muted)
                        }
                        Text("Sample carrier").font(.footnote).foregroundStyle(palette.muted)
                            .padding(.horizontal, 6).padding(.vertical, 2)
                            .background(palette.inset, in: RoundedRectangle(cornerRadius: 5))
                        if sample.id == 0 {
                            ViewThatFits(in: .horizontal) {
                                HStack(spacing: 7) { sampleAction("Add contact", "person.fill.badge.plus"); sampleAction("Block or report", "nosign") }
                                VStack(alignment: .leading, spacing: 6) { sampleAction("Add contact", "person.fill.badge.plus"); sampleAction("Block or report", "nosign") }
                            }.padding(.top, 9)
                        }
                    }
                    Spacer(minLength: 0)
                    phoneBadge
                }.padding(14).card(palette)
            }
        }.padding(.horizontal, 15)
    }
    private func sampleAction(_ label: String, _ icon: String) -> some View {
        Label(label, systemImage: icon).font(.caption).foregroundStyle(palette.muted)
            .padding(.horizontal, 10).padding(.vertical, 7)
            .overlay { Capsule().strokeBorder(palette.border) }
    }
    private var phoneBadge: some View {
        Image(systemName: "phone.fill").font(.system(size: 16, weight: .semibold))
            .foregroundStyle(palette.muted).frame(width: 34, height: 34)
            .background(palette.inset, in: Circle()).accessibilityHidden(true)
    }
    private func initial(_ initials: String, colored: Bool, size: CGFloat) -> some View {
        Text(initials).font(.system(size: size * 0.37, weight: .medium))
            .foregroundStyle(colored ? Color.white : palette.muted)
            .frame(width: size, height: size)
            .background(colored ? palette.buttonBlue : palette.background, in: Circle())
            .overlay { Circle().strokeBorder(palette.border) }
            .accessibilityHidden(true)
    }
}

private extension View {
    func card(_ palette: HomePalette) -> some View {
        background(palette.surface, in: RoundedRectangle(cornerRadius: 12))
            .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border) }
            .shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
    }
}
