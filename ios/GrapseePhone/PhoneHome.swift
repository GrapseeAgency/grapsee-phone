import SwiftUI
import UIKit
import EventKit
import EventKitUI

struct PhoneHome: View {
    @State private var tab = 2
    @Environment(\.colorScheme) private var scheme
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
    @State private var selectedDetail: SavedLine?
    @State private var detailHistory = false
    @State private var contactQuery = ""
    @State private var contactFilter = "All"
    @State private var searchQuery = ""
    @State private var searchFilter = "All Results"
    @State private var recentFilter = "All Calls"
    @State private var searchReturn = 2
    @FocusState private var searchFocused: Bool
    @State private var contactEditing = false
    @State private var myCardEditing = false
    @State private var editName = ""
    @State private var editPhone = ""
    @State private var editMeta = ContactMeta()
    @State private var emailRecipient: String?
    @State private var contactMenu = false
    @State private var recentMenu = false
    @State private var contactData = ""
    @State private var myCardData = ""
    @State private var birthdayDraft: BirthdayDraft?
    private struct LocalDetails: Codable {
        var contacts: String
        var profile: String
    }
    private struct BirthdayDraft: Identifiable {
        let id = UUID()
        let title: String
        let date: Date
    }
    private struct ContactMeta: Codable {
        var kind = "Mobile"
        var group = ""
        var alternate = ""
        var email = ""
        var birthday = ""
    }
    private struct MyCard: Codable {
        var name = ""
        var number = ""
        var email = ""
    }
    private var contactMeta: [String:ContactMeta] { decode(contactData, fallback: [:]) }
    private var myCard: MyCard { decode(myCardData, fallback: MyCard()) }
    private func meta(_ line: SavedLine) -> ContactMeta { contactMeta[line.number] ?? ContactMeta() }
    @State private var lineInfo = false
    @State private var assigning: String?
    @State private var editingNote = false
    @State private var noteDraft = ""
    @State private var searchFavorites = ""
    @State private var reordering = false
    @State private var addingFavorite = false
    @State private var messageRecipient: String?
    @AppStorage("phone.favoriteOrder.v1") private var favoriteData = ""
    @AppStorage("phone.speedDial.v1") private var speedData = ""
    @AppStorage("phone.notes.v1") private var notesData = ""
    private var preferred: [String] { decode(favoriteData, fallback: [String]()) }
    private var assignments: [String:String] { decode(speedData, fallback: [:]) }
    private var notes: [String:String] { decode(notesData, fallback: [:]) }
    private var favorites: [SavedLine] {
        preferred.compactMap { n in lines.first(where: { $0.number == n }) }
    }
    private var matches: [SavedLine] {
        guard !number.isEmpty, let n = normalized else { return [] }
        return lines.filter { $0.number.hasPrefix(n) }
    }
    @FocusState private var editingNumber: Bool
    @Environment(\.openURL) private var openURL
    private var tint: Color { palette.blue }
    private let rows = [["1","2","3"],["4","5","6"],["7","8","9"],["*","0","#"]]
    private let legends = ["2":"ABC","3":"DEF","4":"GHI","5":"JKL","6":"MNO","7":"PQRS","8":"TUV","9":"WXYZ","0":"+"]
    private var draft: DialRules.Draft { DialRules.inspect(number) }
    private var normalized: String? { draft.number }

    var body: some View {
        VStack(spacing: 0) {
            Group {
            if let detail = selectedDetail {
                if detailHistory { history(detail) } else { contactDetail(detail) }
            } else if tab == 4 {
                recentPage
            } else if tab == 5 {
                searchPage
            } else if tab == 3 {
                favoritesPage
            } else if tab == 2 {
                PhoneReferenceHome(lines: lines, favorites: favorites, palette: palette,
                    openKeypad: { tab = 0 },
                    openSaved: { tab = 1 },
                    openFavorites: { tab = 3 },
                    openRecent: { tab = 4 },
                    openSearch: { openPhoneSearch(from: 2) },
                    openDetail: { selectedDetail = $0; detailHistory = false },
                    useNumber: { n in number = n; draftFeedback = nil; tab = 0 })
            } else if tab == 0 {
                keypadPage
            } else {
                contactsPage
            }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            if !editingNumber && selectedDetail == nil && tab != 5 {
                HStack(spacing: 0) {
                    homeTab("Home", "house.fill", 2)
                    homeTab("Contacts", "person.2.fill", 1)
                    homeTab("Keypad", "circle.grid.3x3.fill", 0)
                }
                .padding(.top, 10)
                .padding(.bottom, 5)
                .background(palette.background)
                .overlay(alignment: .top) { Rectangle().fill(palette.border).frame(height: 0.5) }
            }
        }.background(palette.background.ignoresSafeArea()).tint(tint)
        .onChange(of: tab) { _ in draftFeedback = nil }
        .task {
            #if DEBUG && targetEnvironment(simulator)
            if PhoneHandoffFixture.isEnabled { tab = 0; lines = []; canSave = false; return }
            #endif
            do {
                lines = try LineStore.read()
                if let data = try LineStore.readLocalDetails() {
                    let details = try JSONDecoder().decode(LocalDetails.self, from: data)
                    if !details.contacts.isEmpty { _ = try JSONDecoder().decode([String:ContactMeta].self, from: Data(details.contacts.utf8)) }
                    if !details.profile.isEmpty { _ = try JSONDecoder().decode(MyCard.self, from: Data(details.profile.utf8)) }
                    contactData = details.contacts
                    myCardData = details.profile
                    let numbers = Set(lines.map(\.number))
                    contactData = encode(contactMeta.filter { numbers.contains($0.key) })
                }
                canSave = true
            } catch { canSave=false; notice="Saved numbers or contact data could not be loaded. Stored data has not been changed." } }
        .alert("Calling line", isPresented: $lineInfo) {
            Button("OK", role: .cancel) {}
        } message: { Text("iOS selects the calling line when you open the system Phone app. SIM selection, carrier labels and voicemail access are not available here.") }
        .confirmationDialog("Open Messages?", isPresented: Binding(get: { messageRecipient != nil }, set: { if !$0 { messageRecipient = nil } }), titleVisibility: .visible, presenting: messageRecipient) { recipient in
            Button("Open Messages") {
                messageRecipient = nil
                if let n = DialRules.normalized(recipient), let messageURL = URL(string: "sms:" + n) {
                    openURL(messageURL) { accepted in if !accepted { notice = "Messages is unavailable." } }
                }
            }
            Button("Cancel", role: .cancel) { messageRecipient = nil }
        } message: { _ in Text("The system composer opens. Nothing is sent automatically.") }
        .accessibilityHidden(addingFavorite || assigning != nil || editingNote || contactEditing || myCardEditing || contactMenu || recentMenu)
        .overlay {
            if addingFavorite { selectionSheet }
            else if let key = assigning { assignmentSheet(key) }
            else if editingNote { noteSheet }
            else if contactEditing { contactEditor }
            else if myCardEditing { myCardEditor }
            else if contactMenu { contactOptions }
            else if recentMenu { recentOptions }
        }
        .confirmationDialog("Open email composer?", isPresented: Binding(get: { emailRecipient != nil }, set: { if !$0 { emailRecipient = nil } }), titleVisibility: .visible, presenting: emailRecipient) { recipient in
            Button("Open Mail") {
                emailRecipient = nil
                guard validEmail(recipient), let mailURL = URL(string: "mailto:" + recipient) else { return }
                openURL(mailURL) { accepted in if !accepted { notice = "No compatible email composer is available." } }
            }
            Button("Cancel", role: .cancel) { emailRecipient = nil }
        } message: { _ in Text("Nothing is sent automatically. This is not a GrapMail sync connection.") }
        .confirmationDialog("Continue with "+chosen+"?",isPresented:$confirmDial,titleVisibility:.visible) {
            Button("Open phone app") {
                guard let n=DialRules.normalized(chosen), let url=URL(string:"tel:"+n) else { return }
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
        .sheet(item: $birthdayDraft) { draft in
            if #available(iOS 17.0, *) {
                BirthdayCalendarEditor(title: draft.title, date: draft.date, dismiss: { birthdayDraft = nil })
            }
        }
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
            selectedDetail = nil
            tab = index
        } label: {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 22, weight: .medium))
                    .accessibilityHidden(true)
                Text(title).font(.caption.weight(tab == index ? .semibold : .regular))
            }
            .foregroundStyle((tab == index || ([3,4].contains(tab) && index == 2)) ? palette.blue : palette.muted)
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

    private func decode<T: Decodable>(_ raw: String, fallback: T) -> T {
        (try? JSONDecoder().decode(T.self, from: Data(raw.utf8))) ?? fallback
    }
    private func encode<T: Encodable>(_ value: T) -> String {
        guard let data = try? JSONEncoder().encode(value) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }
    private func prepare(_ n: String) {
        guard let value = DialRules.normalized(n) else { return }
        editingNumber = false
        number = n
        chosen = value
        draftFeedback = nil
        confirmDial = true
    }
    private func editSaved(_ raw: String) {
        guard canSave, let n = DialRules.normalized(raw) else { return }
        chosen = n
        label = lines.first(where: { $0.number == n })?.name ?? ""
        editing = true
    }
    private func append(_ key: String) {
        editingNumber = false
        draftFeedback = nil
        if key == "*" || key == "#" {
            guard number.utf16.count < 80 else { return }
            number += key
            reportDraftFeedback("Service codes are not supported. Remove the symbol before continuing.")
        } else if key == "+" {
            if number.isEmpty { number += "+" }
        } else if number.utf16.count < 80 { number += key }
    }
    private func speedPress(_ key: String) {
        if key == "0" {
            if number.isEmpty { append("+") }
        } else if let n = assignments[key], lines.contains(where: { $0.number == n }) {
            prepare(n)
        } else if key == "1" {
            lineInfo = true
        } else if ["2","3","4","5","6","7","8","9"].contains(key), canSave {
            assigning = key
        }
    }
    private var green: Color { Color(red: 0.07, green: 0.67, blue: 0.48) }
    @ScaledMetric(relativeTo: .title2) private var digitDiameter = 60.0
    private var keypadPage: some View {
        ScrollView {
            VStack(spacing: 11) {
                TextField("Phone number", text: Binding(get: { number }, set: { number = $0; draftFeedback = nil }))
                    .keyboardType(.phonePad).focused($editingNumber)
                    .font(.largeTitle.monospacedDigit()).multilineTextAlignment(.center)
                    .foregroundStyle(palette.ink).accessibilityLabel("Phone number")
                    .padding(.top, 20)
                Button { lineInfo = true } label: {
                    Label("System calling line", systemImage: "chevron.down")
                        .font(.footnote.weight(.medium)).padding(8).background(palette.inset, in: RoundedRectangle(cornerRadius: 7))
                }.buttonStyle(.plain).foregroundStyle(palette.muted)
                Text(draftFeedback ?? keypadHint).font(.caption).foregroundStyle(palette.muted)
                    .multilineTextAlignment(.center).accessibilityIdentifier("numberDraftStatus")
                if !matches.isEmpty {
                    VStack(spacing: 0) {
                        ForEach(matches.prefix(3)) { line in
                            Button { number = line.number; editingNumber = false } label: {
                                HStack(spacing: 12) {
                                    avatar(line, size: 34)
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(line.name).font(.body.weight(.medium))
                                        Text(line.number).font(.caption).foregroundStyle(palette.muted)
                                    }
                                    Spacer()
                                }.padding(10).foregroundStyle(palette.ink)
                            }.buttonStyle(.plain)
                        }
                    }.card(palette)
                }
                VStack(spacing: 12) {
                    ForEach(rows, id: \.self) { row in
                        HStack(spacing: 0) {
                            ForEach(row, id: \.self) { key in
                                VStack(spacing: 0) {
                                        Text(key).font(.system(.title, design: .default).weight(.regular))
                                        if key == "1" { Image(systemName: "recordingtape").font(.caption2) }
                                        else if let letters = legends[key] { Text(letters).font(.caption2).tracking(1.5).foregroundStyle(palette.muted) }
                                    }.frame(width: min(digitDiameter, 90), height: min(digitDiameter, 90))
                                        .background(palette.surface, in: Circle())
                                        .overlay { Circle().strokeBorder(palette.border, lineWidth: 0.65) }
                                        .shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
                                    .contentShape(Circle())
                                    .gesture(LongPressGesture(minimumDuration: 0.5).exclusively(before: TapGesture()).onEnded { result in
                                        switch result { case .first(_): speedPress(key); case .second(_): append(key) }
                                    })
                                    .accessibilityElement(children: .ignore)
                                    .accessibilityAddTraits(.isButton)
                                    .accessibilityLabel(Text(key))
                                    .accessibilityAction { append(key) }
                                    .accessibilityAction(named: Text(key == "0" ? "International prefix plus" : "Speed dial")) { speedPress(key) }
                                    .foregroundStyle(palette.ink).frame(maxWidth: .infinity)
                            }
                        }
                    }
                }.padding(.vertical, 6)
                HStack {
                    Button { editSaved(number) } label: { Image(systemName: "person.crop.circle.badge.plus").font(.title2).frame(width: 44, height: 44) }
                        .disabled(normalized == nil || !canSave).accessibilityLabel("Save number")
                        .frame(maxWidth: .infinity)
                    Button { prepare(number) } label: {
                        Image(systemName: "phone.fill").font(.title2).foregroundStyle(.white)
                            .frame(width: 52, height: 52).background(green, in: Circle())
                    }.disabled(normalized == nil).accessibilityLabel("Continue to phone").frame(maxWidth: .infinity)
                    Button {
                        if !number.isEmpty { number.removeLast() }
                        draftFeedback = nil
                        if number.isEmpty { reportDraftFeedback("Phone number cleared.") }
                    } label: { Image(systemName: "delete.left").font(.title2).frame(width: 44, height: 44) }
                        .disabled(number.isEmpty).accessibilityLabel("Delete last character").frame(maxWidth: .infinity)
                }.foregroundStyle(palette.muted).buttonStyle(.plain)
                HStack {
                    Button("International prefix plus") { append("+") }.disabled(!number.isEmpty)
                    Spacer()
                    Button("Clear number") { number = ""; reportDraftFeedback("Phone number cleared.") }.disabled(number.isEmpty)
                }.font(.caption).foregroundStyle(palette.blue)
            }.padding(.horizontal, 15).padding(.bottom, 18)
        }.background(palette.background)
    }
    private func pageHeader(_ title: String, back: @escaping () -> Void, add: (() -> Void)? = nil) -> some View {
        HStack(spacing: 14) {
            Button(action: back) { Image(systemName: "chevron.left").font(.title3).frame(width: 36, height: 44) }
                .accessibilityLabel("Back")
            Text(title).font(.title3.weight(.semibold)).foregroundStyle(palette.ink)
            Spacer()
            if let add = add { Button(action: add) { Image(systemName: "plus").font(.title2).frame(width: 44, height: 44) }.accessibilityLabel("Add Favorite Contact") }
        }.foregroundStyle(palette.muted).buttonStyle(.plain)
    }
    private func avatar(_ line: SavedLine, size: CGFloat) -> some View {
        Text(String(line.name.prefix(1)).uppercased()).font(.system(size: size * 0.48))
            .frame(width: size, height: size).background(palette.buttonBlue, in: Circle()).foregroundStyle(.white)
            .accessibilityHidden(true)
    }
    private func actionPill(_ title: String, _ icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Label(title, systemImage: icon).font(.caption.weight(.medium)).foregroundStyle(palette.ink)
                .padding(.horizontal, 8).frame(minHeight: 35)
                .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(palette.border, lineWidth: 0.65) }
        }.buttonStyle(.plain)
    }
    private func history(_ line: SavedLine) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 15) {
                pageHeader("Call History", back: { detailHistory = false })
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 14) {
                        avatar(line, size: 56)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(line.name).font(.title2.weight(.semibold)).foregroundStyle(palette.ink)
                            Text(line.number).font(.body).foregroundStyle(palette.muted)
                            Text("Saved on this device").font(.caption).foregroundStyle(palette.muted)
                        }
                    }
                    ViewThatFits(in: .horizontal) {
                        HStack { actionPill("Call", "phone.fill") { prepare(line.number) }; actionPill("Message", "message") { messageRecipient = line.number }; actionPill("Video", "video") { notice = "System video calling is unavailable in this app." }; actionPill("Contact", "person.crop.circle") { editSaved(line.number) } }
                        VStack(alignment: .leading) { HStack { actionPill("Call", "phone.fill") { prepare(line.number) }; actionPill("Message", "message") { messageRecipient = line.number } }; HStack { actionPill("Video", "video") { notice = "System video calling is unavailable in this app." }; actionPill("Contact", "person.crop.circle") { editSaved(line.number) } } }
                    }
                }.padding(14).card(palette)
                Text("CALL HISTORY WITH " + line.name.uppercased()).font(.footnote).foregroundStyle(palette.muted)
                VStack(alignment: .leading, spacing: 8) {
                    Text("System call history unavailable").font(.body.weight(.medium)).foregroundStyle(palette.ink)
                    Text("iOS does not make the system Phone call log or recordings available to this app. View them in Phone.").font(.subheadline).foregroundStyle(palette.muted)
                }.padding(14).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                VStack(alignment: .leading, spacing: 8) {
                    Text("TOTAL HISTORY SUMMARY").font(.footnote).foregroundStyle(palette.muted)
                    Text("Unavailable").foregroundStyle(palette.ink)
                }.padding(14).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                VStack(alignment: .leading, spacing: 8) {
                    Text("LOCAL NOTE").font(.footnote).foregroundStyle(palette.muted)
                    Text(notes[line.number].flatMap { $0.isEmpty ? nil : $0 } ?? "No note yet").foregroundStyle(palette.ink)
                    actionPill("Add call note", "doc.text") { noteDraft = notes[line.number] ?? ""; editingNote = true }
                }.padding(14).frame(maxWidth: .infinity, alignment: .leading).card(palette)
            }.padding(15)
        }.background(palette.background)
    }
    private var favoritesPage: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 15) {
                pageHeader("Favorites & Speed Dial", back: { tab = 2 }, add: { addingFavorite = true })
                HStack(spacing: 8) {
                    HStack { Image(systemName: "magnifyingglass"); TextField("Search favorite contacts...", text: $searchFavorites) }
                        .padding(10).card(palette)
                    actionPill(reordering ? "Done" : "Reorder", "arrow.up.arrow.down") { reordering.toggle() }
                }.foregroundStyle(palette.muted)
                Text("FAVORITE CONTACTS").font(.footnote).foregroundStyle(palette.muted)
                if favorites.isEmpty { Text("No favorite contacts yet. Add a saved number.").font(.subheadline).foregroundStyle(palette.muted) }
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 155), spacing: 10)], spacing: 10) {
                    ForEach(favorites.filter { searchFavorites.isEmpty || $0.name.localizedCaseInsensitiveContains(searchFavorites) || $0.number.contains(searchFavorites) }) { line in
                        VStack(alignment: .leading, spacing: 8) {
                            Button { selectedDetail = line; detailHistory = false } label: {
                                HStack(spacing: 8) {
                                    avatar(line, size: 36)
                                    VStack(alignment: .leading) {
                                        Text(line.name).font(.body.weight(.medium)).foregroundStyle(palette.ink)
                                        Text(line.number).font(.caption).foregroundStyle(palette.muted)
                                    }
                                }
                            }.buttonStyle(.plain)
                            if reordering {
                                HStack {
                                    Button { moveFavorite(line.number, -1) } label: { Image(systemName: "arrow.up") }.accessibilityLabel("Move earlier")
                                    Button { moveFavorite(line.number, 1) } label: { Image(systemName: "arrow.down") }.accessibilityLabel("Move later")
                                    Spacer()
                                    Button(role: .destructive) { favoriteData = encode(preferred.filter { $0 != line.number }) } label: { Image(systemName: "minus.circle") }.accessibilityLabel("Remove favorite")
                                }.buttonStyle(.borderless).disabled(!canSave)
                            } else {
                                ViewThatFits(in: .horizontal) {
                                    HStack(spacing: 5) { actionPill("Call", "phone.fill") { prepare(line.number) }; actionPill("Message", "message") { messageRecipient = line.number } }
                                    VStack(alignment: .leading, spacing: 5) { actionPill("Call", "phone.fill") { prepare(line.number) }; actionPill("Message", "message") { messageRecipient = line.number } }
                                }
                            }
                        }.padding(11).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                    }
                }
                Text("SPEED DIAL KEYPAD ASSIGNMENTS (LONG-PRESS TO REVIEW)").font(.footnote).foregroundStyle(palette.muted)
                VStack(spacing: 0) {
                    HStack { Text("1").font(.caption.monospaced()); Image(systemName: "recordingtape"); Text("Voicemail"); Spacer(); Text("System Phone only").font(.caption).foregroundStyle(palette.muted) }.padding(10)
                    ForEach(2...9, id: \.self) { digit in
                        let key = String(digit)
                        Button { assigning = key } label: {
                            HStack(spacing: 8) {
                                Text(key).font(.caption.monospaced()).padding(5).overlay { RoundedRectangle(cornerRadius: 4).strokeBorder(palette.border) }
                                if let n = assignments[key], let line = lines.first(where: { $0.number == n }) {
                                    avatar(line, size: 20); Text(line.name); Spacer(); Text(line.number).font(.caption).foregroundStyle(palette.muted)
                                } else {
                                    Text("Unassigned"); Spacer(minLength: 2); Text("+ Assign Speed Dial").font(.caption.weight(.medium)).foregroundStyle(palette.blue)
                                }
                            }.foregroundStyle(palette.ink).padding(9)
                        }.buttonStyle(.plain).disabled(!canSave)
                    }
                }.card(palette)
                actionPill("Add Favorite Contact", "plus") { addingFavorite = true }.frame(maxWidth: .infinity)
            }.padding(15)
        }.background(palette.background)
    }
    private func storeDetails(contacts: String, profile: String) throws {
        let data = try JSONEncoder().encode(LocalDetails(contacts: contacts, profile: profile))
        try LineStore.writeLocalDetails(data)
        contactData = contacts
        myCardData = profile
    }
    private func birthdayComponents(_ raw: String) -> DateComponents? {
        let format = DateFormatter()
        format.calendar = Calendar(identifier: .gregorian)
        format.locale = Locale(identifier: "en_US_POSIX")
        format.dateFormat = "yyyy-MM-dd"
        format.isLenient = false
        guard let date = format.date(from: raw), format.string(from: date) == raw else { return nil }
        return format.calendar.dateComponents([.month, .day], from: date)
    }
    private func openBirthdayCalendar(_ line: SavedLine) {
        #if DEBUG && targetEnvironment(simulator)
        if PhoneHandoffFixture.isEnabled { return }
        #endif
        guard #available(iOS 17.0, *) else { notice = "Calendar event editing without permission requires iOS 17 or later. No calendar access has been requested."; return }
        guard let matching = birthdayComponents(meta(line).birthday) else {
            notice = "Enter a birthday as YYYY-MM-DD before opening Calendar."; return
        }
        let calendar = Calendar(identifier: .gregorian)
        let today = calendar.startOfDay(for: Date())
        guard let next = calendar.nextDate(after: today.addingTimeInterval(-1), matching: matching, matchingPolicy: .strict) else {
            notice = "Unable to find the next matching birthday."; return
        }
        birthdayDraft = BirthdayDraft(title: line.name + " birthday", date: next)
    }
    private func validEmail(_ value: String) -> Bool {
        if value.isEmpty || value.count > 254 { return false }
        let components = value.split(separator: "@", omittingEmptySubsequences: false)
        let permitted = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789._+-@")
        return components.count == 2 && !components[0].isEmpty && components[1].contains(".") && value.unicodeScalars.allSatisfy(permitted.contains)
    }
    private func openPhoneSearch(from: Int) {
        searchReturn = from
        searchQuery = ""
        searchFilter = "All Results"
        tab = 5
        searchFocused = true
    }
    private func contactMatch(_ line: SavedLine, _ query: String) -> Bool {
        if query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return true }
        let m = meta(line)
        let term = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let numberTerm = DialRules.normalized(term)
        return [line.name, line.number, m.email, m.group, m.alternate].contains { $0.localizedCaseInsensitiveContains(term) }
            || (numberTerm.map { line.number.contains($0) || m.alternate.contains($0) } ?? false)
    }
    private var groups: [String] { Array(Set(lines.map { meta($0).group }.filter { !$0.isEmpty })).sorted() }
    private var visibleContacts: [SavedLine] {
        lines.filter { line in
            contactMatch(line, contactQuery) &&
            (contactFilter == "All" || contactFilter == "Local / On-Device" ||
             (contactFilter == "Favorites" && preferred.contains(line.number)) ||
             (contactFilter == "Groups / Labels" && !meta(line).group.isEmpty) ||
             (contactFilter.hasPrefix("Group: ") && meta(line).group == String(contactFilter.dropFirst(7))))
        }
    }
    private func initialGroup(_ line: SavedLine) -> String {
        guard let first = line.name.first, first.isLetter else { return "#" }
        return String(first).uppercased()
    }
    private func sectionLabel(_ title: String) -> some View {
        Text(title).font(.caption.weight(.medium)).foregroundStyle(palette.muted)
            .padding(.leading, 4).frame(maxWidth: .infinity, alignment: .leading)
    }
    private func chipStrip(_ items: [String], selected: String, onTap: @escaping (String) -> Void) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 7) {
                ForEach(items, id: \.self) { title in
                    Button { onTap(title) } label: {
                        Text(title).font(.subheadline.weight(.medium))
                            .foregroundStyle(title == selected ? Color.white : palette.ink)
                            .padding(.horizontal, 10).padding(.vertical, 6)
                            .background(title == selected ? palette.buttonBlue : palette.inset, in: RoundedRectangle(cornerRadius: 8))
                            .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(title == selected ? Color.clear : palette.border, lineWidth: 0.65) }
                            .frame(minHeight: 44)
                    }.buttonStyle(.plain).accessibilityAddTraits(title == selected ? [.isSelected] : [])
                }
            }
        }
    }
    private func circleAction(_ title: String, _ symbol: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol).font(.subheadline.weight(.medium)).foregroundStyle(palette.muted)
                .frame(width: 34, height: 34).background(palette.inset, in: Circle())
                .frame(minWidth: 44, minHeight: 44)
        }.buttonStyle(.plain).accessibilityLabel(title)
    }
    private func rowDivider() -> some View {
        Rectangle().fill(palette.border).frame(height: 0.65).accessibilityHidden(true)
    }
    private func contactRow(_ line: SavedLine, message: Bool = false) -> some View {
        HStack(spacing: 9) {
            Button { searchFocused = false; detailHistory = false; selectedDetail = line } label: {
                HStack(spacing: 10) {
                    avatar(line, size: 35)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(line.name).font(.body.weight(.medium)).foregroundStyle(palette.ink)
                        Text(([line.number, meta(line).kind, meta(line).group].filter { !$0.isEmpty }).joined(separator: " • "))
                            .font(.caption).foregroundStyle(palette.muted)
                    }
                    Spacer(minLength: 0)
                }.frame(minHeight: 44).contentShape(Rectangle())
            }.buttonStyle(.plain)
            if preferred.contains(line.number) {
                Image(systemName: "star.fill").font(.caption).foregroundStyle(.orange).accessibilityLabel("Favorite")
            }
            circleAction("Review call", "phone.fill") { prepare(line.number) }
            if message { circleAction("Message", "message.fill") { searchFocused = false; messageRecipient = line.number } }
        }.padding(.horizontal, 10).padding(.vertical, 6)
    }
    private func beginNewContact() {
        guard canSave else { notice = "Contact storage is unavailable."; return }
        chosen = ""; editName = ""; editPhone = ""; editMeta = ContactMeta(); contactEditing = true
    }
    private func beginContactEdit(_ line: SavedLine) {
        guard canSave else { notice = "Contact storage is unavailable."; return }
        chosen = line.number; editName = line.name; editPhone = line.number; editMeta = meta(line); contactEditing = true
    }
    private func beginMyCard() {
        guard canSave else { notice = "Profile storage is unavailable."; return }
        editName = myCard.name; editPhone = myCard.number; editMeta = ContactMeta(email: myCard.email); myCardEditing = true
    }
    private var contactsPage: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            VStack(alignment: .leading, spacing: 3) {
                                Text("Contacts").font(.title2.weight(.semibold)).foregroundStyle(palette.ink)
                                Text("\(lines.count) contacts").font(.subheadline).foregroundStyle(palette.muted)
                            }
                            Spacer()
                            Button(action: beginNewContact) { Image(systemName: "plus").font(.title2).frame(width: 44, height: 44) }.accessibilityLabel("Add Contact")
                            Button { contactMenu = true } label: { Image(systemName: "ellipsis").rotationEffect(.degrees(90)).frame(width: 40, height: 44) }.accessibilityLabel("Contact options")
                        }.foregroundStyle(palette.muted).buttonStyle(.plain)
                        HStack(spacing: 8) {
                            Image(systemName: "magnifyingglass").foregroundStyle(palette.muted)
                            TextField("Search \(lines.count) contacts...", text: $contactQuery).font(.body).foregroundStyle(palette.ink)
                            circleAction("Voice search availability", "mic.fill") { notice = "Voice search is unavailable. Type a name or number." }
                        }.padding(.horizontal, 12).card(palette)
                        chipStrip(["All", "Local / On-Device", "GrapMail Synced", "Favorites", "Groups / Labels"] + groups.map { "Group: " + $0 }, selected: contactFilter) { contactFilter = $0 }
                        Button(action: beginMyCard) {
                            HStack(spacing: 12) {
                                Image(systemName: "person.crop.circle.fill").font(.system(size: 38)).foregroundStyle(palette.muted)
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(myCard.name.isEmpty ? "My Card" : myCard.name).font(.body.weight(.medium)).foregroundStyle(palette.ink)
                                    Text(myCard.email.isEmpty ? "My Card • Local profile" : "My Card • " + myCard.email).font(.caption).foregroundStyle(palette.muted)
                                }
                                Spacer()
                                Image(systemName: "square.and.pencil").foregroundStyle(palette.muted)
                                Image(systemName: "chevron.right").font(.caption).foregroundStyle(palette.muted)
                            }.padding(14).card(palette)
                        }.buttonStyle(.plain)
                        if contactFilter == "GrapMail Synced" {
                            Text("GrapMail contact sync is not available. Only numbers saved in this app are shown.").font(.subheadline).foregroundStyle(palette.muted).padding(14).card(palette)
                        } else if visibleContacts.isEmpty {
                            VStack(alignment: .leading, spacing: 8) {
                                Text(lines.isEmpty ? "No saved numbers yet" : "No matching contacts").font(.body.weight(.medium)).foregroundStyle(palette.ink)
                                Text("Add saved contacts or enter another search.").font(.subheadline).foregroundStyle(palette.muted)
                                Button("Add Contact", action: beginNewContact).font(.subheadline.weight(.semibold)).foregroundStyle(palette.blue)
                            }.padding(14).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                        } else {
                            ForEach(Array(Set(visibleContacts.map(initialGroup))).sorted(), id: \.self) { initial in
                                sectionLabel(initial)
                                VStack(spacing: 0) {
                                    ForEach(visibleContacts.filter { initialGroup($0) == initial }) { line in
                                        contactRow(line)
                                        if line.id != visibleContacts.filter({ initialGroup($0) == initial }).last?.id { rowDivider() }
                                    }
                                }.card(palette).id(initial)
                            }
                        }
                    }.padding(15).padding(.trailing, visibleContacts.isEmpty ? 0 : 14).padding(.bottom, 66)
                }
                .overlay(alignment: .trailing) {
                    if !visibleContacts.isEmpty {
                        ScrollView(showsIndicators: false) {
                            VStack(spacing: 1) {
                                ForEach(Array(Set(visibleContacts.map(initialGroup))).sorted(), id: \.self) { initial in
                                    Button(initial) { withAnimation { proxy.scrollTo(initial, anchor: .top) } }
                                        .font(.caption2).foregroundStyle(palette.muted)
                                        .frame(minWidth: 22, minHeight: 24)
                                }
                            }
                        }.frame(maxHeight: 310)
                    }
                }
            }
            Button(action: beginNewContact) {
                Image(systemName: "plus").font(.title2.weight(.semibold)).foregroundStyle(.white)
                    .frame(width: 52, height: 52).background(palette.buttonBlue, in: Circle())
                    .shadow(color: .black.opacity(0.18), radius: 5, y: 3)
            }.buttonStyle(.plain).padding(15).accessibilityLabel("Add Contact")
        }.background(palette.background)
    }
    private var recentPage: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        pageHeader("Recent Calls", back: { tab = 2 })
                        circleAction("Phone Search", "magnifyingglass") { openPhoneSearch(from: 4) }
                        circleAction("Recent call options", "ellipsis") { recentMenu = true }
                    }
                    chipStrip(["All Calls", "Missed", "Outgoing", "Incoming", "Spam", "Recorded"], selected: recentFilter) { recentFilter = $0 }
                    sectionLabel(recentFilter.uppercased())
                    VStack(alignment: .leading, spacing: 10) {
                        Label("System call history unavailable", systemImage: "clock.arrow.circlepath").font(.body.weight(.medium)).foregroundStyle(palette.ink)
                        Text("iOS does not expose Phone call logs or recordings to Grapsee Phone. Carrier, missed, incoming and outgoing records cannot be read here. Open Phone to view actual calls.").font(.subheadline).foregroundStyle(palette.muted)
                        actionPill("Search saved contacts", "magnifyingglass") { openPhoneSearch(from: 4) }
                    }.padding(15).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                }.padding(15)
            }
            Button { tab = 0 } label: {
                Image(systemName: "circle.grid.3x3.fill").font(.title2).foregroundStyle(.white)
                    .frame(width: 52, height: 52).background(palette.buttonBlue, in: Circle())
            }.buttonStyle(.plain).padding(15).accessibilityLabel("Open keypad")
        }.background(palette.background)
    }
    private var searchContacts: [SavedLine] {
        searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? [] : lines.filter { contactMatch($0, searchQuery) }
    }
    private var searchNotes: [SavedLine] {
        guard !searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return [] }
        return lines.filter { line in
            guard let note = notes[line.number], !note.isEmpty else { return false }
            return note.localizedCaseInsensitiveContains(searchQuery) || contactMatch(line, searchQuery)
        }
    }
    private var searchPage: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Button { searchFocused = false; tab = searchReturn } label: { Image(systemName: "chevron.left").frame(width: 38, height: 44) }.accessibilityLabel("Back")
                TextField("Search saved numbers and notes...", text: $searchQuery)
                    .font(.body).focused($searchFocused).submitLabel(.search).onSubmit { searchFocused = false }.foregroundStyle(palette.ink)
                if !searchQuery.isEmpty { Button { searchQuery = "" } label: { Image(systemName: "xmark.circle.fill").frame(width: 32, height: 44) }.accessibilityLabel("Clear search") }
                circleAction("Voice search availability", "mic.fill") { notice = "Voice search is unavailable. Type a name or number." }
            }.buttonStyle(.plain).foregroundStyle(palette.muted)
                .padding(.horizontal, 8).background(palette.surface, in: Capsule())
                .overlay { Capsule().strokeBorder(palette.border, lineWidth: 0.65) }.padding(15)
            let counts = ["All Results (\(searchContacts.count + searchNotes.count))", "Contacts (\(searchContacts.count))", "Call History", "Messages", "Notes (\(searchNotes.count))"]
            let selected = counts.first(where: { $0 == searchFilter || $0.hasPrefix(searchFilter + " (") }) ?? "All Results"
            chipStrip(counts, selected: selected) { title in
                searchFilter = title.components(separatedBy: " (").first ?? title
            }.padding(.horizontal, 15)
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if searchFilter == "All Results" || searchFilter == "Contacts" {
                        sectionLabel("CONTACTS MATCHING YOUR SEARCH")
                        if searchContacts.isEmpty {
                            Text(searchQuery.isEmpty ? "Enter a name or number." : "No matching saved contacts.").font(.subheadline).foregroundStyle(palette.muted).padding(12).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                        } else {
                            VStack(spacing: 0) {
                                ForEach(searchContacts) { line in
                                    contactRow(line, message: true)
                                    if line.id != searchContacts.last?.id { rowDivider() }
                                }
                            }.card(palette)
                        }
                    }
                    if searchFilter == "All Results" || searchFilter == "Call History" || searchFilter == "Messages" {
                        sectionLabel(searchFilter == "Messages" ? "MESSAGES" : "RECENT CALLS")
                        Text("System call history and message contents are not available to this app.").font(.subheadline).foregroundStyle(palette.muted).padding(12).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                    }
                    if searchFilter == "All Results" || searchFilter == "Notes" {
                        sectionLabel("LOCAL CONTACT NOTES")
                        if searchNotes.isEmpty {
                            Text("No matching notes.").font(.subheadline).foregroundStyle(palette.muted).padding(12).frame(maxWidth: .infinity, alignment: .leading).card(palette)
                        } else {
                            VStack(spacing: 0) {
                                ForEach(searchNotes) { line in
                                    Button { searchFocused = false; selectedDetail = line; detailHistory = false } label: {
                                        HStack(spacing: 8) {
                                            Image(systemName: "note.text").foregroundStyle(palette.muted)
                                            VStack(alignment: .leading, spacing: 4) {
                                                Text("Note in " + line.name + "'s contact card").font(.subheadline.weight(.medium)).foregroundStyle(palette.ink)
                                                Text(notes[line.number] ?? "").font(.caption).foregroundStyle(palette.muted).lineLimit(2)
                                            }
                                            Spacer()
                                            Image(systemName: "chevron.right").foregroundStyle(palette.muted)
                                        }.padding(12)
                                    }.buttonStyle(.plain)
                                    if line.id != searchNotes.last?.id { rowDivider() }
                                }
                            }.card(palette)
                        }
                        if searchFilter == "All Results" {
                            Text("GrapMail directory search is unavailable.").font(.caption).foregroundStyle(palette.muted)
                        }
                    }
                }.padding(15)
            }
        }.background(palette.background).onAppear { searchFocused = true }
    }
    private func detailRow(_ label: String, value: String, hint: String = "", icon: String? = nil, action: (() -> Void)? = nil) -> some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 3) {
                Text(label).font(.caption).foregroundStyle(palette.muted)
                Text(value).font(.body.weight(.medium)).foregroundStyle(palette.ink)
                if !hint.isEmpty { Text(hint).font(.caption).foregroundStyle(palette.muted) }
            }
            Spacer(minLength: 0)
            if let icon = icon, let action = action { circleAction(label, icon, action: action) }
        }.padding(.horizontal, 14).padding(.vertical, 8)
    }
    private func toggleFavorite(_ line: SavedLine) {
        guard canSave else { return }
        favoriteData = encode(preferred.contains(line.number) ? preferred.filter { $0 != line.number } : preferred + [line.number])
    }
    private func contactDetail(_ line: SavedLine) -> some View {
        let info = meta(line)
        return ScrollView {
            VStack(alignment: .leading, spacing: 13) {
                HStack(spacing: 0) {
                    pageHeader("Contact Details", back: { selectedDetail = nil })
                    circleAction("Toggle favorite", preferred.contains(line.number) ? "star.fill" : "star") { toggleFavorite(line) }
                    circleAction("Edit contact", "pencil") { beginContactEdit(line) }
                    circleAction("Contact options", "ellipsis") { contactMenu = true }
                }
                VStack(spacing: 9) {
                    avatar(line, size: 62)
                    Text(line.name).font(.title.weight(.semibold)).foregroundStyle(palette.ink)
                    Text(([info.group, preferred.contains(line.number) ? "Favorite Contact" : "Local Contact"].filter { !$0.isEmpty }).joined(separator: " • "))
                        .font(.caption).foregroundStyle(palette.muted).padding(.horizontal, 9).padding(.vertical, 5).background(palette.inset, in: Capsule())
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 5) {
                            actionPill("Call", "phone.fill") { prepare(line.number) }
                            actionPill("Message", "message") { messageRecipient = line.number }
                            actionPill("Video", "video") { notice = "System video calling is unavailable." }
                            actionPill("GrapMail", "envelope") { if validEmail(info.email) { emailRecipient = info.email } else { notice = "Add an email address to open an email composer. GrapMail sync is not connected." } }
                        }
                        VStack(spacing: 6) {
                            HStack { actionPill("Call", "phone.fill") { prepare(line.number) }; actionPill("Message", "message") { messageRecipient = line.number } }
                            HStack { actionPill("Video", "video") { notice = "System video calling is unavailable." }; actionPill("GrapMail", "envelope") { if validEmail(info.email) { emailRecipient = info.email } else { notice = "Add an email address first; GrapMail sync is unavailable." } } }
                        }
                    }
                }.padding(14).frame(maxWidth: .infinity).card(palette)
                sectionLabel("CONTACT INFORMATION")
                VStack(spacing: 0) {
                    detailRow(info.kind + " • Primary", value: line.number, hint: "System calling line", icon: "phone.fill") { prepare(line.number) }
                    rowDivider()
                    detailRow("Alternate number", value: info.alternate.isEmpty ? "Not set" : info.alternate, hint: "Local-only", icon: info.alternate.isEmpty ? "pencil" : "phone.fill") {
                        if info.alternate.isEmpty { beginContactEdit(line) } else { prepare(info.alternate) }
                    }
                    rowDivider()
                    detailRow("Email", value: info.email.isEmpty ? "Not set" : info.email, hint: "Local-only; not synced", icon: "envelope") {
                        if validEmail(info.email) { emailRecipient = info.email } else { beginContactEdit(line) }
                    }
                    rowDivider()
                    detailRow("Birthday", value: info.birthday.isEmpty ? "Not set" : info.birthday, hint: "Open Calendar event editor", icon: "calendar") {
                        if info.birthday.isEmpty { beginContactEdit(line) } else { openBirthdayCalendar(line) }
                    }
                }.card(palette)
                sectionLabel("RECENT ACTIVITY & NOTES")
                VStack(spacing: 0) {
                    detailRow("Last interaction", value: "Unavailable", hint: "System call history not accessible", icon: "chevron.right") { detailHistory = true }
                    rowDivider()
                    detailRow("Notes", value: notes[line.number].flatMap { $0.isEmpty ? nil : $0 } ?? "No note yet", hint: "Private • Local-only", icon: "pencil") {
                        noteDraft = notes[line.number] ?? ""; editingNote = true
                    }
                }.card(palette)
                sectionLabel("PREFERENCES & ROUTING")
                VStack(spacing: 0) {
                    detailRow("Preferred SIM Line", value: "System controlled")
                    rowDivider(); detailRow("Custom Ringtone", value: "System controlled")
                    rowDivider(); detailRow("Route Directly to Voicemail", value: "Unavailable")
                    rowDivider(); detailRow("Block this Caller", value: "Use system Phone settings")
                }.card(palette)
                HStack {
                    ShareLink(item: ([line.name, line.number, info.alternate, info.email].filter { !$0.isEmpty }).joined(separator: "\n")) {
                        Label("Share Contact", systemImage: "square.and.arrow.up").font(.subheadline).foregroundStyle(palette.blue).padding(10).card(palette)
                    }
                    Spacer()
                    Button("Delete Contact", role: .destructive) { chosen = line.number; confirmRemove = true }.font(.subheadline).padding(10).card(palette)
                }
            }.padding(15)
        }.background(palette.background)
    }
    private func editorField(_ title: String, value: Binding<String>, keyboard: UIKeyboardType = .default) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(.caption).foregroundStyle(palette.muted)
            TextField(title, text: value).font(.body).foregroundStyle(palette.ink)
                .keyboardType(keyboard).textInputAutocapitalization(keyboard == .default ? .sentences : .never)
        }.padding(12).background(palette.inset, in: RoundedRectangle(cornerRadius: 12))
            .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: 0.65) }
    }
    private func saveContactEdit() {
        guard canSave, let normalized = DialRules.normalized(editPhone) else { notice = "Enter a valid phone number."; return }
        if !chosen.isEmpty && normalized != chosen { notice = "The primary number identifies this saved contact. Add a new contact for another primary number."; return }
        guard let next = DialRules.saved(lines, raw: normalized, label: editName) else { notice = "Enter a valid name and number."; return }
        let alt = editMeta.alternate.trimmingCharacters(in: .whitespacesAndNewlines)
        if !alt.isEmpty && DialRules.normalized(alt) == nil { notice = "Check the alternate number."; return }
        let email = editMeta.email.trimmingCharacters(in: .whitespacesAndNewlines)
        if !email.isEmpty && !validEmail(email) { notice = "Enter a valid email address."; return }
        if !editMeta.birthday.isEmpty && birthdayComponents(editMeta.birthday) == nil { notice = "Enter the birthday as YYYY-MM-DD."; return }
        var info = editMeta
        info.kind = String(info.kind.prefix(30)); info.group = String(info.group.prefix(40)); info.birthday = String(info.birthday.prefix(40))
        info.alternate = alt.isEmpty ? "" : DialRules.normalized(alt) ?? ""; info.email = email
        do { try LineStore.write(next) }
        catch { notice = "Could not save the contact."; return }
        lines = next
        var all = contactMeta; all[normalized] = info
        do { try storeDetails(contacts: encode(all), profile: myCardData) }
        catch {
            canSave = false
            notice = "The number and name were saved, but contact details were not. Reopen Phone before trying again."
            contactEditing = false
            return
        }
        selectedDetail = next.first(where: { $0.number == normalized }); detailHistory = false
        contactEditing = false
    }
    private var contactEditor: some View {
        tactileSheet(title: chosen.isEmpty ? "Add Contact" : "Edit Contact", subtitle: "Saved only in Grapsee Phone.", close: { contactEditing = false }, primary: saveContactEdit) {
            editorField("Name", value: $editName)
            editorField("Primary phone number", value: $editPhone, keyboard: .phonePad).disabled(!chosen.isEmpty)
            editorField("Number label", value: $editMeta.kind)
            editorField("Group / label", value: $editMeta.group)
            editorField("Alternate number", value: $editMeta.alternate, keyboard: .phonePad)
            editorField("Email address", value: $editMeta.email, keyboard: .emailAddress)
            editorField("Birthday (YYYY-MM-DD)", value: $editMeta.birthday)
        }
    }
    private var myCardEditor: some View {
        tactileSheet(title: "My Card", subtitle: "Local profile. No account needed.", close: { myCardEditing = false }, primary: {
            guard canSave else { return }
            let email = editMeta.email.trimmingCharacters(in: .whitespacesAndNewlines)
            if !email.isEmpty && !validEmail(email) { notice = "Enter a valid email address."; return }
            let phone = editPhone.trimmingCharacters(in: .whitespacesAndNewlines)
            if !phone.isEmpty && DialRules.normalized(phone) == nil { notice = "Check your phone number."; return }
            do {
                let profile = encode(MyCard(name: String(editName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80)), number: phone.isEmpty ? "" : DialRules.normalized(phone) ?? "", email: email))
                try storeDetails(contacts: contactData, profile: profile)
                myCardEditing = false
            } catch { notice = "Could not save your local profile." }
        }) {
            editorField("Name", value: $editName)
            editorField("Phone number", value: $editPhone, keyboard: .phonePad)
            editorField("Email address", value: $editMeta.email, keyboard: .emailAddress)
        }
    }
    private var contactOptions: some View {
        tactileSheet(title: "Contact options", subtitle: "Manage your local contacts.", close: { contactMenu = false }) {
            if let line = selectedDetail {
                sheetOption("Edit contact", detail: "Update local details", icon: "pencil") { contactMenu = false; beginContactEdit(line) }
                sheetOption("Call History", detail: "System history availability", icon: "clock") { contactMenu = false; detailHistory = true }
                sheetOption("Delete contact", detail: "Remove from this app only", icon: "trash") { contactMenu = false; chosen = line.number; confirmRemove = true }
            } else {
                sheetOption("Add Contact", detail: "Save a number", icon: "plus") { contactMenu = false; beginNewContact() }
                sheetOption("My Card", detail: "Edit local profile", icon: "person.crop.circle") { contactMenu = false; beginMyCard() }
                sheetOption("Favorites & Speed Dial", detail: "Manage favorites", icon: "star") { contactMenu = false; tab = 3 }
            }
        }
    }
    private var recentOptions: some View {
        tactileSheet(title: "Recent Calls", subtitle: "System call history access is unavailable.", close: { recentMenu = false }) {
            sheetOption("Contact search", detail: "Find locally saved numbers", icon: "magnifyingglass") { recentMenu = false; openPhoneSearch(from: 4) }
            sheetOption("Open keypad", detail: "Prepare a phone number", icon: "circle.grid.3x3.fill") { recentMenu = false; tab = 0 }
        }
    }
    private func moveFavorite(_ number: String, _ offset: Int) {
        guard canSave else { return }
        var array = preferred
        guard let i = array.firstIndex(of: number), array.indices.contains(i + offset) else { return }
        array.swapAt(i, i + offset)
        favoriteData = encode(array)
    }
    private func tactileSheet<Content: View>(
        title: String, subtitle: String, close: @escaping () -> Void, primary: (() -> Void)? = nil,
        @ViewBuilder content: @escaping () -> Content
    ) -> some View {
        GeometryReader { proxy in
            ZStack {
                Color(red: 0.125, green: 0.11, blue: 0.094).opacity(scheme == .dark ? 0.55 : 0.40)
                    .ignoresSafeArea().onTapGesture(perform: close).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 14) {
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 5) {
                            Text(title).font(.title3.weight(.semibold)).foregroundStyle(palette.ink)
                            Text(subtitle).font(.footnote).foregroundStyle(palette.muted)
                        }
                        Spacer(minLength: 6)
                        Button(action: close) {
                            Image(systemName: "xmark").font(.subheadline.weight(.medium))
                                .frame(width: 44, height: 44).background(palette.inset, in: Circle())
                        }.buttonStyle(.plain).foregroundStyle(palette.muted).accessibilityLabel("Close")
                    }
                    ViewThatFits(in: .vertical) {
                        VStack(alignment: .leading, spacing: 8) { content() }.fixedSize(horizontal: false, vertical: true)
                        ScrollView { VStack(alignment: .leading, spacing: 8) { content() } }
                    }
                    Rectangle().fill(palette.border).frame(height: 0.65)
                    HStack {
                        Button("Cancel", action: close).font(.body.weight(.medium))
                            .frame(minHeight: 44).foregroundStyle(palette.muted)
                        Spacer()
                        if let primary = primary {
                            Button(action: primary) {
                                Text("Save").font(.body.weight(.semibold)).foregroundStyle(.white)
                                    .padding(.horizontal, 22).frame(minHeight: 44)
                                    .background(palette.buttonBlue, in: RoundedRectangle(cornerRadius: 12))
                            }.disabled(!canSave)
                        }
                    }.buttonStyle(.plain)
                }
                .padding(20)
                .frame(maxWidth: 440)
                .frame(maxHeight: max(1, proxy.size.height - 36))
                .background(palette.surface, in: RoundedRectangle(cornerRadius: 22))
                .overlay { RoundedRectangle(cornerRadius: 22).strokeBorder(palette.border, lineWidth: 0.65) }
                .shadow(color: .black.opacity(0.18), radius: 18, x: 0, y: 9)
                .padding(18)
            }
        }
        .accessibilityElement(children: .contain)
    }
    private func sheetOption(_ title: String, detail: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon).font(.body.weight(.medium)).foregroundStyle(palette.blue)
                    .frame(width: 34, height: 34).background(palette.blue.opacity(0.11), in: RoundedRectangle(cornerRadius: 10))
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).font(.subheadline.weight(.medium)).foregroundStyle(palette.ink)
                    Text(detail).font(.caption).foregroundStyle(palette.muted)
                }
                Spacer(minLength: 4)
                Image(systemName: "chevron.right").font(.caption).foregroundStyle(palette.muted)
            }.padding(10).frame(minHeight: 52)
                .background(palette.inset.opacity(0.50), in: RoundedRectangle(cornerRadius: 13))
                .overlay { RoundedRectangle(cornerRadius: 13).strokeBorder(palette.border, lineWidth: 0.65) }
        }.buttonStyle(.plain)
    }
    private var selectionSheet: some View {
        tactileSheet(title: "Add Favorite Contact", subtitle: "Choose a locally saved number.", close: { addingFavorite = false }) {
            ForEach(lines.filter { !preferred.contains($0.number) }) { line in
                sheetOption(line.name, detail: line.number, icon: "person.crop.circle") {
                    if canSave { favoriteData = encode(preferred + [line.number]) }
                    addingFavorite = false
                }
            }
            sheetOption("Save a new number", detail: "Enter a number on the keypad first.", icon: "plus") {
                addingFavorite = false; tab = 0
            }
        }
    }
    private func assignmentSheet(_ key: String) -> some View {
        tactileSheet(title: "Assign Speed Dial", subtitle: "Long-press \(key) to review the selected number.", close: { assigning = nil }) {
            if lines.isEmpty {
                Text("Save a number first.").font(.subheadline).foregroundStyle(palette.muted)
            }
            ForEach(lines) { line in
                sheetOption(line.name, detail: line.number, icon: assignments[key] == line.number ? "checkmark.circle.fill" : "person.crop.circle") {
                    if canSave {
                        var map = assignments; map[key] = line.number; speedData = encode(map)
                    }
                    assigning = nil
                }
            }
            if assignments[key] != nil {
                sheetOption("Clear assignment", detail: "Leave this key unassigned.", icon: "xmark.circle") {
                    if canSave { var map = assignments; map.removeValue(forKey: key); speedData = encode(map) }
                    assigning = nil
                }
            }
        }
    }
    private var noteSheet: some View {
        tactileSheet(title: "Call note", subtitle: "Stored only on this device.", close: { editingNote = false }, primary: {
            if let line = selectedDetail, canSave { var map = notes; map[line.number] = String(noteDraft.prefix(2000)); notesData = encode(map) }
            editingNote = false
        }) {
            TextEditor(text: $noteDraft).font(.body).foregroundStyle(palette.ink)
                .scrollContentBackground(.hidden).padding(8).frame(minHeight: 130)
                .background(palette.inset, in: RoundedRectangle(cornerRadius: 12))
                .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: 0.65) }
                .accessibilityLabel("Local call note")
        }
    }
    private var overline: some View { Text("GRAPSEE  /  PHONE").font(.caption.weight(.semibold)).tracking(2).foregroundStyle(tint) }
    private func persist(_ next:[SavedLine]) {
        guard canSave else { return }
        do {
            try LineStore.write(next)
            lines=next
            let numbers = Set(next.map(\.number))
            favoriteData = encode(preferred.filter { numbers.contains($0) })
            speedData = encode(assignments.filter { numbers.contains($0.value) })
            notesData = encode(notes.filter { numbers.contains($0.key) })
            let pruned = encode(contactMeta.filter { numbers.contains($0.key) })
            contactData = pruned
            if let selected = selectedDetail { selectedDetail = next.first(where: { $0.number == selected.number }) }
            do { try storeDetails(contacts: pruned, profile: myCardData) }
            catch {
                canSave = false
                notice = "The saved-number list changed, but contact metadata could not be updated. Reopen Phone before making another change."
            }
        }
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
    let favorites: [SavedLine]
    let palette: HomePalette
    let openKeypad: () -> Void
    let openSaved: () -> Void
    let openFavorites: () -> Void
    let openRecent: () -> Void
    let openSearch: () -> Void
    let openDetail: (SavedLine) -> Void
    let useNumber: (String) -> Void
    @State private var filter = "All"
    @State private var search = ""
    @State private var expanded = true
    @State private var panel: String?
    @FocusState private var searching: Bool
    private let categories = ["All", "Missed", "Contacts", "Non-spam", "Spam", "Voicemail"]

    private var matched: [SavedLine] {
        let query = search.trimmingCharacters(in: .whitespacesAndNewlines)
        return query.isEmpty ? lines : lines.filter {
            $0.name.localizedCaseInsensitiveContains(query) || $0.number.contains(query)
        }
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    searchBar
                    filters
                    favoritesCard.padding(.horizontal, 15)
                    if filter == "Contacts" || !search.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        savedResults
                    } else {
                        emptyHistory
                    }
                }.padding(.top, 14).padding(.bottom, 76)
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
                            panelAction("Recent Calls", "clock.arrow.circlepath") { panel = nil; openRecent() }
                            panelAction("Favorites & Speed Dial", "star.fill") { panel = nil; openFavorites() }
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
            Button(action: openSearch) {
                Text("Search saved numbers...").font(.body).foregroundStyle(palette.muted)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }.accessibilityLabel("Phone Search")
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
            .overlay { Capsule().strokeBorder(palette.border, lineWidth: 0.65) }
            .shadow(color: palette.shadow, radius: 3, x: 0, y: 2)
            .padding(.horizontal, 15)
    }
    private var filters: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(categories, id: \.self) { item in
                    Button {
                        if item != "Contacts" && item != "All" { openRecent() }
                        filter = item
                        search = ""
                        searching = false
                    } label: {
                        HStack(spacing: 4) {
                            if item == "Spam" {
                                Image(systemName: "exclamationmark.octagon.fill").font(.caption2)
                            }
                            Text(item)
                                .font(.subheadline.weight(.medium))
                        }
                        .padding(.horizontal, 10).padding(.vertical, 5)
                        .foregroundStyle(filter == item ? Color.white : palette.ink)
                        .background(filter == item ? palette.buttonBlue : palette.inset,
                                    in: RoundedRectangle(cornerRadius: 8))
                        .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(filter == item ? Color.clear : palette.border, lineWidth: 0.65) }
                        .frame(minHeight: 44)
                    }.buttonStyle(.plain)
                        .accessibilityAddTraits(filter == item ? [.isSelected] : [])
                }
            }.padding(.horizontal, 15)
        }
    }
    private var favoritesCard: some View {
        VStack(alignment: .leading, spacing: 3) {
            HStack {
                Button { expanded.toggle() } label: {
                    HStack(spacing: 6) {
                        Text("Favorites").font(.subheadline.weight(.medium))
                        Image(systemName: expanded ? "chevron.down" : "chevron.right").font(.caption)
                    }.frame(minHeight: 44)
                }.accessibilityValue(expanded ? "Expanded" : "Collapsed")
                Spacer()
                Button {
                    openFavorites()
                } label: { Label("Manage", systemImage: "plus").font(.subheadline) }
                    .frame(minHeight: 44)
            }.foregroundStyle(palette.muted).buttonStyle(.plain)
            if expanded {
                if favorites.isEmpty {
                    Text(search.isEmpty ? "Save a number to keep it close at hand." : "No matching saved numbers.")
                        .font(.footnote).foregroundStyle(palette.muted).padding(.bottom, 6)
                } else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 16) {
                            ForEach(favorites) { line in
                                Button {
                                    useNumber(line.number)
                                } label: {
                                    HStack(spacing: 6) {
                                        initial(String(line.name.prefix(1)), colored: true, size: 22)
                                        Text(line.name).font(.subheadline).foregroundStyle(palette.ink)
                                    }.frame(minHeight: 44)
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("Prepare \(line.name)'s number")

                            }
                        }
                    }
                }
            }
        }.padding(.horizontal, 14).padding(.vertical, 4).card(palette)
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
                Button { openDetail(line) } label: {
                    HStack(spacing: 14) {
                        initial(String(line.name.prefix(1)), colored: true, size: 36)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(line.name).font(.body.weight(.medium)).foregroundStyle(palette.ink)
                            Text(line.number).font(.subheadline).foregroundStyle(palette.muted)
                        }
                        Spacer()
                        phoneBadge
                    }.padding(.horizontal, 14).padding(.vertical, 11).card(palette)
                }.buttonStyle(.plain)
            }
        }.padding(.horizontal, 15)
    }
    private var emptyHistory: some View {
        VStack(alignment: .leading, spacing: 9) {
            Text(filter == "All" ? "Recent calls" : filter)
                .font(.subheadline.weight(.medium)).foregroundStyle(palette.muted)
                .padding(.leading, 14)
            VStack(alignment: .leading, spacing: 5) {
                HStack {
                    Image(systemName: filter == "Voicemail" ? "recordingtape" : "clock.arrow.circlepath")
                        .font(.title3).foregroundStyle(palette.blue)
                    Text(filter == "All" ? "Call history unavailable" : "\(filter) unavailable")
                        .font(.body.weight(.medium)).foregroundStyle(palette.ink)
                }
                Text("System call log, voicemail and spam records are not available to this app.")
                    .font(.subheadline).foregroundStyle(palette.muted)
                Button("Recent Calls", action: openRecent)
                    .font(.subheadline.weight(.semibold)).foregroundStyle(palette.blue)
                    .frame(minHeight: 44)
            }.padding(12).frame(maxWidth: .infinity, alignment: .leading).card(palette)
        }.padding(.horizontal, 15)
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
            .overlay { Circle().strokeBorder(colored ? Color.clear : palette.border, lineWidth: 0.65) }
            .accessibilityHidden(true)
    }
}

private extension View {
    func card(_ palette: HomePalette) -> some View {
        background(palette.surface, in: RoundedRectangle(cornerRadius: 12))
            .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: 0.65) }
            .shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
    }
}

// Apple EventKitUI iOS 17+ out-of-process editor; only the person can save.
@available(iOS 17.0, *)
private struct BirthdayCalendarEditor: UIViewControllerRepresentable {
    let title: String
    let date: Date
    let dismiss: () -> Void
    final class Coordinator: NSObject, EKEventEditViewDelegate {
        let store = EKEventStore()
        let onClose: () -> Void
        init(onClose: @escaping () -> Void) { self.onClose = onClose }
        func eventEditViewController(_ controller: EKEventEditViewController, didCompleteWith action: EKEventEditViewAction) {
            onClose()
        }
    }
    func makeCoordinator() -> Coordinator { Coordinator(onClose: dismiss) }
    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let editor = EKEventEditViewController()
        editor.eventStore = context.coordinator.store
        let event = EKEvent(eventStore: context.coordinator.store)
        let calendar = Calendar(identifier: .gregorian)
        event.title = title
        event.isAllDay = true
        event.startDate = calendar.startOfDay(for: date)
        event.endDate = calendar.date(byAdding: .day, value: 1, to: event.startDate)
        editor.event = event
        editor.editViewDelegate = context.coordinator
        return editor
    }
    func updateUIViewController(_ uiViewController: EKEventEditViewController, context: Context) {}
}
