import SwiftUI
import UIKit
import EventKit
import EventKitUI

struct PhoneHome: View {
    @State private var tab = 2
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dynamicTypeSize) private var typeSize
    private var palette: HomePalette { HomePalette(dark:scheme == .dark, accountPaper:toolPath.last == .account || toolPath.last == .menu || fullPagePresented) }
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
    @State private var toolPath: [PhoneToolPage] = []
    @State private var returnAnchors: [PhoneToolPage: String] = [:]
    @State private var homeFilter = "All"
    @State private var homeFavoritesExpanded = true
    @State private var requestSearchFocus = false
    @FocusState private var settingsSearchFocused: Bool
    @State private var toolInfoPage: PhoneToolPage?
    @State private var preferences = PhonePreferences()
    @State private var settingsSearch = ""
    @State private var settingsSearchVisible = false
    @State private var settingsInfo: String?
    @State private var resetSettingsConfirm = false
    @State private var advancedStatus = ""
    @State private var replyEditor = false
    @State private var replyIndex: Int?
    @State private var replyReorderIndex: Int?
    @State private var replyDraft = ""
    @State private var replyCopied = false
    @State private var recordingFilter = "All"
    @ScaledMetric(relativeTo: .headline) private var toolHeaderSize: CGFloat = 17
    @ScaledMetric(relativeTo: .body) private var toolBodySize: CGFloat = 13
    @ScaledMetric(relativeTo: .caption) private var toolCaptionSize: CGFloat = 11
    @State private var mailboxFilter = "All Voicemails"
    @State private var warningQuery = ""
    @State private var warningNumber = ""
    @State private var warningLabel = ""
    @State private var warningEditor = false
    @State private var mailboxEditor = false
    @State private var mailboxDraft = ""
    @State private var localWarnings: [String:String] = [:]
    @State private var mailboxNumber = ""
    @State private var recentMenu = false
    @State private var contactData = ""
    @State private var myCardData = ""
    @State private var birthdayDraft: BirthdayDraft?
    private struct LocalDetails: Codable {
        var contacts: String
        var profile: String
        var warnings: [String:String]? = nil
        var mailbox: String? = nil
        var preferences: PhonePreferences? = nil
        // Optional fields preserve the previous split-file format on upgrade.
        var savedLines: [SavedLine]? = nil
        var favoriteOrder: [String]? = nil
        var speedDial: [String:String]? = nil
        var notes: [String:String]? = nil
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
    @State private var favoriteData = ""
    @State private var speedData = ""
    @State private var notesData = ""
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
            if addingFavorite { selectionSheet }
            else if let key = assigning { assignmentSheet(key) }
            else if editingNote { noteSheet }
            else if contactEditing { contactEditor }
            else if myCardEditing { myCardEditor }
            else if warningEditor { numberWarningSheet }
            else if mailboxEditor { mailboxNumberSheet }
            else if let info = toolInfoPage { toolInfoSheet(info) }
            else if replyEditor { replyEditSheet }
            else if let info = settingsInfo { settingsInformationSheet(info) }
            else if editing { saveNumberPage }
            else if let tool = toolPath.last {
                if tool == .account { accountPage } else if tool == .menu { phoneMenuPage } else { phoneToolPage(tool) }
            } else if let detail = selectedDetail {
                if detailHistory { history(detail) } else { contactDetail(detail) }
            } else if tab == 4 {
                recentPage
            } else if tab == 5 {
                searchPage
            } else if tab == 3 {
                favoritesPage
            } else if tab == 2 {
                PhoneReferenceHome(lines: lines, favorites: favorites, palette: palette, filter: $homeFilter, expanded: $homeFavoritesExpanded,
                    openKeypad: { tab = 0 },
                    openSaved: { tab = 1 },
                    openFavorites: { tab = 3 },
                    openRecent: { tab = 4 },
                    openTools: { openRootTool(.tools) },
                    openMenu: { openRootTool(.menu) },
                    openMailbox: { openRootTool(.voicemail) },
                    openSettings: { openRootTool(.settings) },
                    openProfile: { openRootTool(.account) },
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
            if !fullPagePresented && !editingNumber && selectedDetail == nil && tab != 5 && (toolPath.isEmpty || toolPath.last == .voicemail) {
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
        .onChange(of: tab) { next in
            draftFeedback = nil
            if next != 0 { editingNumber = false }
            if next != 5 { searchFocused = false; requestSearchFocus = false }
        }
        .task {
            #if DEBUG && targetEnvironment(simulator)
            if PhoneHandoffFixture.isEnabled { tab = 0; lines = []; canSave = false; return }
            #endif
            do {
                let legacy = UserDefaults.standard
                if let data = try LineStore.readLocalDetails() {
                    let details = try JSONDecoder().decode(LocalDetails.self, from: data)
                    lines = try details.savedLines.map { try DialRules.validatedStoredLines($0) } ?? LineStore.read()
                    if details.savedLines != nil {
                        guard let favorites = details.favoriteOrder, let speed = details.speedDial, let storedNotes = details.notes,
                              DialRules.validLocalAssociations(lines: lines, favorites: favorites, assignments: speed, notes: storedNotes) else { throw LineStore.Fault.malformed }
                        favoriteData = encode(favorites); speedData = encode(speed); notesData = encode(storedNotes)
                    }
                    if !details.contacts.isEmpty { _ = try JSONDecoder().decode([String:ContactMeta].self, from: Data(details.contacts.utf8)) }
                    if !details.profile.isEmpty { _ = try JSONDecoder().decode(MyCard.self, from: Data(details.profile.utf8)) }
                    contactData = details.contacts
                    myCardData = details.profile
                    if let warnings = details.warnings {
                        guard warnings.count <= 100, warnings.allSatisfy({ DialRules.normalized($0.key) == $0.key && !$0.value.isEmpty && $0.value.count <= 120 }) else { throw LineStore.Fault.malformed }
                        localWarnings = warnings
                    }
                    if let mailbox = details.mailbox {
                        guard mailbox.isEmpty || DialRules.normalized(mailbox) == mailbox else { throw LineStore.Fault.malformed }
                        mailboxNumber = mailbox
                    }
                    if let stored = details.preferences {
                        guard stored.isValid else { throw LineStore.Fault.malformed }
                        preferences = stored
                    }
                    let numbers = Set(lines.map(\.number))
                    contactData = encode(contactMeta.filter { numbers.contains($0.key) })
                    if details.savedLines == nil { try readLegacyAssociations(legacy) }
                } else {
                    lines = try LineStore.read()
                    try readLegacyAssociations(legacy)
                }
                canSave = true
            } catch {
                canSave = false
                lines = []; contactData = ""; myCardData = ""; favoriteData = ""; speedData = ""; notesData = ""
                localWarnings = [:]; mailboxNumber = ""; preferences = PhonePreferences()
                notice = "Saved numbers or contact data could not be loaded. Stored data has not been changed. Reopen Phone after unlocking your device."
            } }
        .allowsHitTesting(!hasContextSheet)
        .accessibilityHidden(hasContextSheet)
        .overlay { contextualSheet }
        .sheet(item: $birthdayDraft) { draft in
            if #available(iOS 17.0, *) {
                BirthdayCalendarEditor(title: draft.title, date: draft.date, dismiss: { birthdayDraft = nil })
            }
        }
    }
    /// App-owned review and confirmation sheets use the same theme as Home.
    /// The actual iOS Phone, Messages, Mail and Calendar handoff remains OS-owned.
    private var hasContextSheet: Bool {
        contactMenu || recentMenu || resetSettingsConfirm || lineInfo || confirmDial || confirmRemove ||
        messageRecipient != nil || emailRecipient != nil || replyReorderIndex != nil || !notice.isEmpty
    }
    private func cancelDialReview() {
        confirmDial = false
        reportDraftFeedback("Handoff canceled. No call was placed by Grapsee.")
    }
    private func acceptDialReview() {
        guard confirmDial else { return }
        confirmDial = false
        guard let n = DialRules.normalized(chosen), let url = URL(string:"tel:"+n) else { return }
        openURL(url) { accepted in
            if !accepted { notice = "The phone handoff was declined or is unavailable." }
        }
    }
    private var dialReviewMessage: String {
        (preferences.callWarningsEnabled ? localWarnings[chosen] : nil).map {
            "Your local warning: " + $0 + ". This number is not blocked by the system. Grapsee Phone does not place calls; your device handles the next step."
        } ?? "Grapsee Phone does not place calls. Your device handles the next step."
    }
    @ViewBuilder private var contextualSheet: some View {
        if !notice.isEmpty { noticeSheet }
        else if confirmDial { dialReviewSheet }
        else if let recipient = messageRecipient { messageReviewSheet(recipient) }
        else if let recipient = emailRecipient { emailReviewSheet(recipient) }
        else if confirmRemove { removeReviewSheet }
        else if lineInfo { callingLineSheet }
        else if let index = replyReorderIndex { reorderReplySheet(index) }
        else if contactMenu { contactOptions }
        else if recentMenu { recentOptions }
        else if resetSettingsConfirm { resetSettingsSheet }
    }
    private var noticeSheet: some View {
        tactileSheet(title: "Grapsee Phone", subtitle: "Local app status", close: { notice = "" }, dismissLabel: "OK") {
            Text(notice).font(.body).foregroundStyle(palette.muted)
        }
    }
    private var dialReviewSheet: some View {
        tactileSheet(title: "Continue with " + chosen + "?", subtitle: "Review the exact number", close: cancelDialReview,
                     primaryLabel: "Open phone app", primaryEnabled: DialRules.normalized(chosen) != nil, primary: acceptDialReview) {
            Text(dialReviewMessage).font(.subheadline).foregroundStyle(palette.muted)
        }
    }
    private func messageReviewSheet(_ recipient: String) -> some View {
        tactileSheet(title: "Open Messages?", subtitle: recipient, close: { messageRecipient = nil },
                     primaryLabel: "Open Messages", primaryEnabled: DialRules.normalized(recipient) != nil, primary: {
            messageRecipient = nil
            if let n = DialRules.normalized(recipient), let messageURL = URL(string: "sms:" + n) {
                openURL(messageURL) { accepted in if !accepted { notice = "Messages is unavailable." } }
            }
        }) {
            Text("The system composer opens. Nothing is sent automatically.").font(.subheadline).foregroundStyle(palette.muted)
        }
    }
    private func emailReviewSheet(_ recipient: String) -> some View {
        tactileSheet(title: "Open email composer?", subtitle: recipient, close: { emailRecipient = nil },
                     primaryLabel: "Open Mail", primaryEnabled: validEmail(recipient), primary: {
            emailRecipient = nil
            guard validEmail(recipient), let mailURL = URL(string: "mailto:" + recipient) else { return }
            openURL(mailURL) { accepted in if !accepted { notice = "No compatible email composer is available." } }
        }) {
            Text("Nothing is sent automatically. This is not a GrapMail sync connection.").font(.subheadline).foregroundStyle(palette.muted)
        }
    }
    private var removeReviewSheet: some View {
        tactileSheet(title: "Remove saved number?", subtitle: "Local saved contact", close: { confirmRemove = false },
                     primaryLabel: "Remove", primaryEnabled: canSave, primaryDanger: true, primary: {
            confirmRemove = false
            persist(lines.filter { $0.number != chosen })
        }) {
            Text(chosen + " will be removed from this app only.").font(.subheadline).foregroundStyle(palette.muted)
        }
    }
    private var callingLineSheet: some View {
        tactileSheet(title: "Calling line", subtitle: "System-managed calling", close: { lineInfo = false }, dismissLabel: "OK") {
            Text("iOS selects the calling line when you open the system Phone app. SIM selection, carrier labels and voicemail access are not available here.").font(.subheadline).foregroundStyle(palette.muted)
        }
    }
    private func reorderReplySheet(_ index: Int) -> some View {
        tactileSheet(title: "Reorder response", subtitle: "Change its position in the local list.", close: { replyReorderIndex = nil }) {
            if preferences.replies.indices.contains(index) {
                Text(preferences.replies[index]).font(.subheadline).foregroundStyle(palette.ink)
                sheetOption("Move response earlier", detail: "Move up one position", icon: "chevron.up") {
                    replyReorderIndex = nil
                    moveReply(index, -1)
                }.disabled(index == 0 || !canSave)
                sheetOption("Move response later", detail: "Move down one position", icon: "chevron.down") {
                    replyReorderIndex = nil
                    moveReply(index, 1)
                }.disabled(index == preferences.replies.count - 1 || !canSave)
            }
        }
    }
    private var fullPagePresented: Bool {
        addingFavorite || assigning != nil || editingNote || contactEditing || myCardEditing ||
        warningEditor || mailboxEditor || toolInfoPage != nil || replyEditor || settingsInfo != nil || editing
    }
    private var saveNumberPage: some View {
        formPage(title: "Save number", subtitle: "Saved only in Grapsee Phone.", close: { editing = false }, primary: {
            if let next = DialRules.saved(lines, raw: chosen, label: label), persist(next) { editing = false }
        }, saveEnabled: DialRules.saved(lines, raw: chosen, label: label) != nil) {
            Text(chosen).font(.body.monospacedDigit()).foregroundStyle(palette.ink)
            editorField("Name", value: $label)
            Text(lines.count >= DialRules.capacity && !lines.contains(where: { $0.number == chosen }) ? "Your list is full. Remove a number first." : "Up to 40 characters. Saving again updates the name.")
                .font(.caption).foregroundStyle(palette.muted)
        }
    }
    private func homeTab(_ title: String, _ icon: String, _ index: Int) -> some View {
        let selected = toolPath.last == .voicemail ? index == 2 : (tab == index || ([3, 4].contains(tab) && index == 2))
        return Button {
            editingNumber = false
            selectedDetail = nil
            toolPath = []
            returnAnchors.removeAll()
            tab = index
        } label: {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 22, weight: .medium))
                    .accessibilityHidden(true)
                Text(title).font(.caption.weight(selected ? .semibold : .regular))
            }
            .foregroundStyle(selected ? palette.blue : palette.muted)
            .frame(maxWidth: .infinity, minHeight: 54)
            .contentShape(Rectangle())
        }
        .buttonStyle(PhoneSoftPressStyle())
        .accessibilityIdentifier("phoneBottomTab_" + title)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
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
        if tab == 0 && toolPath.isEmpty { number = n }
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
    private func keypadFeedback() {
        switch preferences.haptics {
        case .off: return
        case .soft: UIImpactFeedbackGenerator(style: .soft).impactOccurred()
        case .crisp: UIImpactFeedbackGenerator(style: .rigid).impactOccurred()
        }
    }
    private func append(_ key: String) {
        keypadFeedback()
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
        guard number.isEmpty else { reportDraftFeedback("Clear the current number before using speed dial."); return }
        if key == "0" {
            if number.isEmpty { append("+") }
        } else if let n = assignments[key], lines.contains(where: { $0.number == n }) {
            prepare(n)
        } else if key == "1" {
            toolPath.append(.voicemail)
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
                Button { toolPath.append(.sim) } label: {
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
                                        Text(key).font((preferences.largeKeypad ? Font.largeTitle : Font.title).weight(.regular))
                                        if key == "1" { Image(systemName: "recordingtape").font(.caption2) }
                                        else if let letters = legends[key] { Text(letters).font(.caption2).tracking(1.5).foregroundStyle(palette.muted) }
                                    }.frame(width: min(digitDiameter + (preferences.largeKeypad ? 14 : 0), 90), height: min(digitDiameter + (preferences.largeKeypad ? 14 : 0), 90))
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
        }.foregroundStyle(palette.muted).buttonStyle(PhoneSoftPressStyle())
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
                                    Button(role: .destructive) { _ = saveAssociations(favorites: preferred.filter { $0 != line.number }) } label: { Image(systemName: "minus.circle") }.accessibilityLabel("Remove favorite")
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
    private func readLegacyAssociations(_ defaults: UserDefaults) throws {
        func read<T: Decodable>(_ type: T.Type, key: String, fallback: T) throws -> T {
            guard let raw = defaults.object(forKey: key) else { return fallback }
            guard let string = raw as? String else { throw LineStore.Fault.malformed }
            if string.isEmpty { return fallback }
            return try JSONDecoder().decode(type, from: Data(string.utf8))
        }
        let numbers = Set(lines.map(\.number))
        let favorites = try read([String].self, key: "phone.favoriteOrder.v1", fallback: [])
        let speed = try read([String:String].self, key: "phone.speedDial.v1", fallback: [:])
        let storedNotes = try read([String:String].self, key: "phone.notes.v1", fallback: [:])
        // Older split writes can leave orphan associations. Do not reattach them to a new contact.
        let liveFavorites = favorites.filter { numbers.contains($0) }
        let liveSpeed = speed.filter { numbers.contains($0.value) }
        let liveNotes = storedNotes.filter { numbers.contains($0.key) }
        guard DialRules.validLocalAssociations(lines: lines, favorites: liveFavorites, assignments: liveSpeed, notes: liveNotes) else { throw LineStore.Fault.malformed }
        favoriteData = encode(liveFavorites); speedData = encode(liveSpeed); notesData = encode(liveNotes)
    }
    private func commitSnapshot(
        saved: [SavedLine]? = nil, contacts: String? = nil, profile: String? = nil,
        warnings: [String:String]? = nil, mailbox: String? = nil, settings: PhonePreferences? = nil,
        favorites: [String]? = nil, speed: [String:String]? = nil, storedNotes: [String:String]? = nil
    ) throws {
        guard canSave else { throw LineStore.Fault.malformed }
        let nextLines = try DialRules.validatedStoredLines(saved ?? lines)
        let nextFavorites = favorites ?? preferred
        let nextSpeed = speed ?? assignments
        let nextNotes = storedNotes ?? notes
        guard DialRules.validLocalAssociations(lines: nextLines, favorites: nextFavorites, assignments: nextSpeed, notes: nextNotes) else { throw LineStore.Fault.malformed }
        let snapshot = LocalDetails(contacts: contacts ?? contactData, profile: profile ?? myCardData,
            warnings: warnings ?? localWarnings, mailbox: mailbox ?? mailboxNumber, preferences: settings ?? preferences,
            savedLines: nextLines, favoriteOrder: nextFavorites, speedDial: nextSpeed, notes: nextNotes)
        // The entire local workspace commits once. No partial number, name, metadata or note writes.
        try LineStore.writeLocalDetails(JSONEncoder().encode(snapshot))
        lines = nextLines; contactData = snapshot.contacts; myCardData = snapshot.profile
        localWarnings = snapshot.warnings ?? [:]; mailboxNumber = snapshot.mailbox ?? ""
        preferences = snapshot.preferences ?? PhonePreferences()
        favoriteData = encode(nextFavorites); speedData = encode(nextSpeed); notesData = encode(nextNotes)
        // Migration is lazy: only after a successful user-requested write.
        // No legacy data can reappear because the snapshot takes precedence.
        for key in ["phone.favoriteOrder.v1", "phone.speedDial.v1", "phone.notes.v1"] {
            UserDefaults.standard.removeObject(forKey: key)
        }
        do { try LineStore.retireLegacyLines() }
        catch { notice = "Change saved. An older local copy could not be removed; retry after unlocking." }
        if let selected = selectedDetail { selectedDetail = nextLines.first { $0.number == selected.number } }
        if contactFilter.hasPrefix("Group: "), !groups.contains(String(contactFilter.dropFirst(7))) { contactFilter = "All" }
    }
    private func storeDetails(contacts: String, profile: String) throws {
        try commitSnapshot(contacts: contacts, profile: profile)
    }
    private func saveAssociations(favorites: [String]? = nil, speed: [String:String]? = nil, storedNotes: [String:String]? = nil) -> Bool {
        do { try commitSnapshot(favorites: favorites, speed: speed, storedNotes: storedNotes); return true }
        catch { notice = "Could not save the change. Previous local data was preserved."; return false }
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
        requestSearchFocus = true
        tab = 5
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
                                    Button { searchFocused = false; selectedDetail = line; detailHistory = false; noteDraft = notes[line.number] ?? ""; editingNote = true } label: {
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
            }.scrollDismissesKeyboard(.interactively)
        }.background(palette.background)
        .task {
            guard requestSearchFocus else { return }
            await Task.yield()
            guard !Task.isCancelled, tab == 5 else { return }
            requestSearchFocus = false
            searchFocused = true
        }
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
        guard canSave else { notice = "Local storage is unavailable."; return }
        _ = saveAssociations(favorites: preferred.contains(line.number) ? preferred.filter { $0 != line.number } : preferred + [line.number])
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
                    detailRow("Preferred SIM Line", value: "System controlled", icon: "simcard") { toolPath.append(.sim) }
                    rowDivider(); detailRow("Custom Ringtone", value: "System controlled")
                    rowDivider(); detailRow("Route Directly to Voicemail", value: "Unavailable")
                    rowDivider(); detailRow("Local call warning", value: "Not a system block", icon: "exclamationmark.shield") { openTool(.blocked); beginWarning(line.number) }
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
        VStack(alignment: .leading, spacing: 3) {
            Text(title).font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted)
            TextField("", text: value, prompt: Text(keyboard == .phonePad ? "Enter number" : keyboard == .emailAddress ? "Enter email" : title == "Name" ? "Enter your name" : "Enter value").foregroundColor(palette.muted.opacity(0.75)))
                .font(.system(size: toolBodySize + 1)).foregroundStyle(palette.ink)
                .keyboardType(keyboard).textInputAutocapitalization(keyboard == .default ? .sentences : .never)
                .accessibilityLabel(title)
        }.frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 7).padding(.horizontal, 11)
            .frame(minHeight: 44)
            .overlay(alignment: .bottom) { palette.border.frame(height: 0.5).accessibilityHidden(true) }
    }
    private func saveContactEdit() {
        guard canSave, let normalized = DialRules.normalized(editPhone) else { notice = "Enter a valid phone number."; return }
        if chosen.isEmpty && lines.contains(where: { $0.number == normalized }) { notice = "This number is already saved. Edit the existing contact to preserve its details."; return }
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
        var all = contactMeta; all[normalized] = info
        do { try commitSnapshot(saved: next, contacts: encode(all)) }
        catch { notice = "Could not save the contact. Previous data was preserved."; return }
        selectedDetail = next.first(where: { $0.number == normalized }); detailHistory = false
        contactEditing = false
    }
    private var contactEditor: some View {
        formPage(title: chosen.isEmpty ? "Add Contact" : "Edit Contact", subtitle: "Saved only in Grapsee Phone.", close: { contactEditing = false }, primary: saveContactEdit) {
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
        formPage(title: "My Card", subtitle: "Local profile. No account needed.", close: { myCardEditing = false }, primary: {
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
            sheetOption("Phone tools", detail: "Calling, voicemail, SIM and privacy", icon: "phone.circle") { recentMenu = false; toolPath = [.tools] }
        }
    }
    private func moveFavorite(_ number: String, _ offset: Int) {
        guard canSave else { return }
        var array = preferred
        guard let i = array.firstIndex(of: number), array.indices.contains(i + offset) else { return }
        array.swapAt(i, i + offset)
        _ = saveAssociations(favorites: array)
    }
    private enum PhoneToolPage: String, CaseIterable {
        case account = "Account & Settings"
        case menu = "Phone"
        case tools = "Phone tools"
        case incoming = "Incoming Call"
        case outgoing = "Outgoing Call"
        case active = "Active Call"
        case conference = "Conference Call"
        case voicemail = "Voicemail"
        case voicemailDetail = "Voicemail Detail"
        case sim = "SIM & Calling Line"
        case blocked = "Blocked Numbers"
        case spam = "Caller ID & Spam"
        case settings = "Phone Settings"
        case recordings = "Call Recordings"
        case forwarding = "Call Forwarding & Waiting"
        case quickResponses = "Quick Responses"
        case sounds = "Sounds & Vibration"
        case accessibility = "Accessibility"
        case wifiCalling = "Wi-Fi Calling"
        case blockingSettings = "Blocked Numbers settings"
        case simNetwork = "SIM & Network"
        case advanced = "Advanced Settings"
        case sip = "SIP & Internet Calling"
        case about = "About Grapsee Phone"
    }
    private func openRootTool(_ page: PhoneToolPage) {
        editingNumber = false
        searchFocused = false
        settingsSearchFocused = false
        returnAnchors.removeAll()
        toolPath = [page]
    }
    private func popTool() {
        settingsSearchFocused = false
        if !toolPath.isEmpty {
            let leaving = toolPath.removeLast()
            returnAnchors[leaving] = nil
        }
    }
    private func activateRouteRow(_ title: String, action: () -> Void) {
        let origin = toolPath.last
        settingsSearchFocused = false
        action()
        if let origin = origin, toolPath.last != origin || fullPagePresented {
            returnAnchors[origin] = title
        }
    }
    @MainActor private func restoreToolAnchor(_ tool: PhoneToolPage, reader: ScrollViewProxy) async {
        guard let anchor = returnAnchors[tool] else { return }
        await Task.yield()
        guard !Task.isCancelled, toolPath.last == tool else { return }
        // Restoration is positional, not an animated scroll through unrelated controls.
        reader.scrollTo(anchor, anchor: .center)
        returnAnchors[tool] = nil
    }
    private func openTool(_ page: PhoneToolPage) {
        editingNumber = false
        searchFocused = false
        settingsSearchFocused = false
        if toolPath.last == page { return }
        if let existing = toolPath.lastIndex(of: page) {
            toolPath = Array(toolPath.prefix(through: existing)); return
        }
        if page == .blocked || page == .spam || page == .blockingSettings { warningQuery = "" }
        if page == .advanced { advancedStatus = "" }
        if page == .quickResponses { replyCopied = false }
        toolPath.append(page)
    }
    // Reference face 672×1456 normalized to a 390pt iPhone: margin 14.5,
    // 12pt card radius, 1px outline ≈ 0.58pt, 56pt call controls.
    private var inSettingsTools: Bool {
        guard let page = toolPath.last else { return false }
        return [.settings, .recordings, .forwarding, .quickResponses, .sounds, .accessibility, .wifiCalling, .spam, .blockingSettings, .simNetwork, .advanced, .sip, .about].contains(page)
    }
    private var settingsIconColor: Color {
        palette.dark ? palette.muted : Color(red: 77/255.0, green: 65/255.0, blue: 50/255.0)
    }
    private func toolHeader(_ page: PhoneToolPage) -> some View {
        HStack(spacing: inSettingsTools ? 4 : 7) {
            Button(action: popTool) {
                Image(systemName: "chevron.left").font(.system(size: 20, weight: .medium))
                    .frame(width: 35, height: 44)
            }.buttonStyle(PhoneSoftPressStyle()).foregroundStyle(palette.muted).accessibilityLabel("Back")
            VStack(alignment: .leading, spacing: 2) {
                Text(page == .blockingSettings ? "Blocked Numbers" : page.rawValue).font(.system(size: toolHeaderSize + (inSettingsTools ? 0.5 : 0), weight: .semibold)).foregroundStyle(palette.ink)
                if page == .recordings {
                    Text("Carrier recordings unavailable").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                }
            }.frame(maxWidth: .infinity, alignment: .leading)
            if page == .settings {
                Button { settingsSearchVisible.toggle(); if !settingsSearchVisible { settingsSearch = "" } } label: {
                    Image(systemName: "magnifyingglass").font(.system(size: 21)).frame(width: 44, height: 44)
                }.buttonStyle(.plain).foregroundStyle(palette.muted).accessibilityLabel("Search settings")
            } else if page == .quickResponses {
                Button { beginReplyEdit(nil) } label: {
                    Image(systemName: "plus").font(.system(size: 21)).frame(width: 44, height: 44)
                }.buttonStyle(.plain).foregroundStyle(palette.muted).accessibilityLabel("Add custom response")
            } else if page == .blocked || page == .blockingSettings {
                Button { beginWarning() } label: { Image(systemName: page == .blockingSettings ? "plus.circle" : "plus").font(.system(size: 21)).frame(width: 44, height: 44) }
                    .buttonStyle(.plain).foregroundStyle(palette.muted).accessibilityLabel("Add local warning")
            } else if page == .sip {
                Button { settingsInfo = "SIP accounts" } label: {
                    Image(systemName: "plus").font(.system(size: 21)).frame(width: 44, height: 44)
                }.buttonStyle(.plain).foregroundStyle(palette.muted).accessibilityLabel("SIP account availability")
            } else if [.sim, .spam, .forwarding, .accessibility, .wifiCalling, .sounds, .simNetwork, .advanced, .about].contains(page) {
                Button {
                    if page == .about { settingsInfo = "Support & Feedback" }
                    else if page == .advanced { settingsInfo = "Advanced Settings" }
                    else { toolInfoPage = page }
                } label: {
                    Image(systemName: page == .spam ? "checkmark.shield" : page == .sounds ? "waveform" : page == .advanced ? "gearshape" : page == .about ? "questionmark.circle" : "info.circle")
                        .font(.system(size: 21, weight: .regular)).frame(width: 44, height: 44)
                }.buttonStyle(.plain).foregroundStyle(palette.muted).accessibilityLabel("Availability information")
            }
            if page != .tools {
                Button { if page == .settings { openTool(.about) } else { toolInfoPage = page } } label: {
                    Image(systemName: page == .settings ? "questionmark.circle" : "ellipsis")
                        .rotationEffect(.degrees(page == .settings ? 0 : 90))
                        .font(.system(size: 19, weight: .semibold)).frame(width: 32, height: 44)
                }.buttonStyle(.plain).foregroundStyle(palette.muted).accessibilityLabel("More information")
            }
        }.frame(minHeight: 46)
    }
    private var toolBackground: Color {
        (palette.dark || palette.accountPaper) ? palette.background : (inSettingsTools ? Color(red: 248/255.0, green: 247/255.0, blue: 243/255.0) : Color(red: 247/255.0, green: 246/255.0, blue: 241/255.0))
    }
    private var toolSurface: Color {
        (palette.dark || palette.accountPaper) ? palette.surface : (inSettingsTools ? Color(red: 254/255.0, green: 253/255.0, blue: 249/255.0) : Color(red: 253/255.0, green: 252/255.0, blue: 248/255.0))
    }
    private var settingsInset: Color {
        palette.dark ? palette.inset : Color(red: 245/255.0, green: 242/255.0, blue: 235/255.0)
    }
    private var toolBorder: Color { (palette.dark || palette.accountPaper) ? palette.border : Color(red: 218/255.0, green: 214/255.0, blue: 205/255.0) }
    private var toolCreamEnd: Color { palette.dark ? palette.background : Color(red: 243/255.0, green: 239/255.0, blue: 228/255.0) }
    private func toolCard<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        content().frame(maxWidth: .infinity, alignment: .leading)
            .background(toolSurface, in: RoundedRectangle(cornerRadius: 12))
            .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(toolBorder, lineWidth: 0.65) }
            .shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
    }
    private func toolCaption(_ title: String) -> some View {
        Text(title).font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted)
            .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 14)
    }
    private func toolPill(_ title: String, _ icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Label(title, systemImage: icon).font(.system(size: toolCaptionSize + 1, weight: .medium))
                .foregroundStyle(palette.ink).padding(.horizontal, 10).padding(.vertical, 7)
                .background(toolSurface, in: Capsule())
                .overlay { Capsule().strokeBorder(toolBorder, lineWidth: 0.65) }
                .frame(minHeight: 44)
        }.buttonStyle(.plain)
    }
    private func statusCard(_ title: String, _ detail: String, icon: String, actionTitle: String? = nil, action: (() -> Void)? = nil) -> some View {
        toolCard {
            HStack(alignment: .center, spacing: 12) {
                Image(systemName: icon).font(.system(size: 23, weight: .medium)).foregroundStyle(palette.muted)
                    .frame(width: 28)
                VStack(alignment: .leading, spacing: 4) {
                    Text(title).font(.system(size: toolBodySize + 1, weight: .semibold)).foregroundStyle(palette.ink)
                    Text(detail).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                }
                Spacer(minLength: 0)
                if let actionTitle = actionTitle, let action = action {
                    toolPill(actionTitle, "info.circle", action: action)
                }
            }.padding(.horizontal, 14).padding(.vertical, 13)
        }
    }
    private func unavailableRow(_ title: String, description: String, icon: String? = nil) -> some View {
        HStack(alignment: .center, spacing: 9) {
            if let icon = icon { Image(systemName: icon).font(.system(size: 17)).foregroundStyle(palette.muted).frame(width: 26) }
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                Text(description).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
            }
            Spacer(minLength: 6)
            Text("Unavailable").font(.system(size: toolCaptionSize - 1, weight: .medium))
                .foregroundStyle(palette.muted).padding(.horizontal, 6).padding(.vertical, 4)
                .background(palette.inset, in: RoundedRectangle(cornerRadius: 4))
        }.padding(.horizontal, 14).padding(.vertical, 10).frame(minHeight: 49)
            .accessibilityElement(children: .combine)
    }
    private func callControlGuide(_ items: [(String,String)]) -> some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(minimum: 64), spacing: 5), count: 3), spacing: 13) {
            ForEach(items.indices, id: \.self) { i in
                VStack(spacing: 5) {
                    Image(systemName: items[i].1).font(.system(size: 21, weight: .medium))
                        .foregroundStyle(palette.muted).frame(width: 56, height: 56)
                        .background(toolSurface, in: Circle())
                        .overlay { Circle().strokeBorder(toolBorder, lineWidth: 0.65) }
                        .shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
                    Text(items[i].0).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                        .multilineTextAlignment(.center)
                }.accessibilityElement(children: .combine)
            }
        }
    }
    private func callIllustration(_ page: PhoneToolPage) -> some View {
        let symbol = page == .incoming ? "phone.arrow.down.left" : page == .outgoing ? "phone.arrow.up.right" : "phone.fill"
        return GeometryReader { proxy in
            let width = min(proxy.size.width, 350)
            ZStack {
                ForEach(0..<4) { i in
                    Circle().strokeBorder(toolBorder.opacity(0.8 - Double(i) * 0.13), lineWidth: 1)
                        .frame(width: width * (CGFloat(0.55) + CGFloat(i) * CGFloat(0.15)), height: width * (CGFloat(0.55) + CGFloat(i) * CGFloat(0.15)))
                }
                Circle().fill(palette.buttonBlue.opacity(0.15)).frame(width: 114, height: 114)
                Circle().fill(palette.buttonBlue.opacity(0.30)).frame(width: 106, height: 106)
                Image(systemName: symbol).font(.system(size: 40, weight: .regular))
                    .foregroundStyle(.white).frame(width: 94, height: 94)
                    .background(palette.buttonBlue, in: Circle())
                    .overlay { Circle().strokeBorder(toolSurface, lineWidth: 3) }
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        }.frame(height: 205).clipped().accessibilityHidden(true)
    }
    private func callGuideFooter(_ text: String) -> some View {
        HStack(spacing: 7) {
            Image(systemName: "info.circle").font(.system(size: 13))
            Text(text).font(.system(size: toolCaptionSize)).multilineTextAlignment(.leading)
        }.foregroundStyle(palette.muted).padding(.horizontal, 12).padding(.vertical, 7)
            .background(toolSurface.opacity(0.65), in: Capsule())
            .overlay { Capsule().strokeBorder(toolBorder, lineWidth: 0.65) }
    }
    private func endGuide(_ title: String, _ symbol: String) -> some View {
        VStack(spacing: 5) {
            Image(systemName: symbol).font(.system(size: 25, weight: .medium))
                .foregroundStyle(palette.muted).frame(width: 56, height: 56)
                .background(toolSurface, in: Circle())
                .overlay { Circle().strokeBorder(toolBorder, lineWidth: 0.65) }
            Text(title).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.muted)
            Text("System only").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
        }.accessibilityElement(children: .combine)
    }
    private func callStatePage(_ page: PhoneToolPage, height: CGFloat) -> some View {
        let isConference = page == .conference
        let subtitle = page == .incoming ? "Incoming caller information unavailable" : page == .outgoing ? "Prepare a number for Phone" : page == .active ? "Active call status unavailable" : "Conference status unavailable"
        return VStack(spacing: 12) {
            HStack {
                Button(action: popTool) { Image(systemName: "chevron.left").font(.system(size: 20)).frame(width: 36, height: 44) }
                    .buttonStyle(.plain).accessibilityLabel("Back")
                Spacer(minLength: 3)
                Label("SYSTEM PHONE • GUIDE ONLY", systemImage: isConference ? "person.2.fill" : "phone.fill")
                    .font(.system(size: toolCaptionSize, weight: .medium))
                Spacer(minLength: 3)
                Button { toolInfoPage = page } label: { Image(systemName: "info.circle").font(.system(size: 19)).frame(width: 36, height: 44) }
                    .buttonStyle(.plain).accessibilityLabel("Availability information")
            }.foregroundStyle(palette.muted)
            if !isConference { callIllustration(page) }
            Text(page.rawValue).font(.largeTitle.weight(.semibold)).foregroundStyle(palette.ink)
                .multilineTextAlignment(.center)
            Text(subtitle).font(.system(size: toolBodySize + 2, weight: .medium))
                .foregroundStyle(palette.muted).multilineTextAlignment(.center)
            if page == .incoming {
                Text("Use iPhone's incoming call screen to respond. Grapsee Phone cannot answer or decline.")
                    .font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).multilineTextAlignment(.center)
                HStack(spacing: 8) {
                    callGuideFooter("Reminders: system Phone")
                    callGuideFooter("Message reply: system Phone")
                }
                Spacer(minLength: height > 720 ? 105 : 28)
                HStack(alignment: .top, spacing: 12) {
                    endGuide("Decline", "phone.down.fill")
                    Spacer()
                    endGuide("Accept", "phone.fill")
                }.padding(.horizontal, 16)
                toolCard {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Quick responses").font(.system(size: toolBodySize, weight: .semibold)).foregroundStyle(palette.ink)
                        Text("System Phone controls incoming call replies. Copy a local template to use manually.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        toolPill("Quick Responses", "message") { openTool(.quickResponses) }
                    }.padding(14)
                }
            } else if page == .outgoing {
                Text("Review the number before opening Phone. This app cannot observe whether it connects.")
                    .font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).multilineTextAlignment(.center)
                callControlGuide([("Speaker", "speaker.wave.2.fill"), ("Keypad", "circle.grid.3x3.fill"), ("Mute", "mic.fill"), ("Add call", "plus"), ("Video", "video.fill"), ("Note", "square.and.pencil")])
                    .padding(.top, 10).padding(.horizontal, 14)
                Button { toolPath = []; selectedDetail = nil; tab = 0 } label: {
                    Label("Open keypad", systemImage: "circle.grid.3x3.fill").font(.system(size: toolBodySize, weight: .semibold))
                        .foregroundStyle(.white).padding(.horizontal, 23).frame(minHeight: 44)
                        .background(palette.buttonBlue, in: Capsule())
                }.buttonStyle(.plain).padding(.top, 12)
                endGuide("End call", "phone.down.fill")
            } else if page == .active {
                Text("Call duration, audio route and connection are not visible to Grapsee Phone.")
                    .font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).multilineTextAlignment(.center)
                callControlGuide([("Speaker", "speaker.wave.2.fill"), ("Keypad", "circle.grid.3x3.fill"), ("Mute", "mic.fill"), ("Hold", "pause.fill"), ("Add call", "plus"), ("Note", "square.and.pencil")])
                    .padding(.top, 10).padding(.horizontal, 14)
                toolCard {
                    HStack(spacing: 10) {
                        Image(systemName: "recordingtape").font(.system(size: 18)).foregroundStyle(palette.muted)
                        VStack(alignment: .leading, spacing: 3) {
                            Text("Call recording unavailable").font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                            Text("No audio is recorded or stored").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        }
                    }.padding(11)
                }.frame(maxWidth: 235)
                endGuide("End call", "phone.down.fill")
            } else {
                Text("Conference calling depends on your iPhone and carrier.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).multilineTextAlignment(.center)
                toolCard {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("PARTICIPANTS").font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted).padding(13)
                        rowDivider()
                        unavailableRow("Participant list unavailable", description: "No active conference or participant data is accessible.", icon: "person.3")
                    }
                }.padding(.top, 8)
                toolCard {
                    HStack(spacing: 4) {
                        let entries = [("Add Caller", "plus"), ("Split Call", "arrow.triangle.branch"), ("Manage", "person.2")]
                        ForEach(entries.indices, id: \.self) { i in
                            let entry = entries[i]
                            VStack(spacing: 4) {
                                Label(entry.0, systemImage: entry.1).font(.system(size: toolCaptionSize, weight: .medium))
                                Text("System only").font(.system(size: toolCaptionSize - 1))
                            }.foregroundStyle(palette.muted).frame(maxWidth: .infinity).padding(6)
                                .background(palette.inset, in: RoundedRectangle(cornerRadius: 7))
                        }
                    }.padding(12)
                }
                callControlGuide([("Speaker", "speaker.wave.2.fill"), ("Keypad", "circle.grid.3x3.fill"), ("Mute", "mic.fill"), ("Hold", "pause.fill"), ("Add call", "plus"), ("Note", "square.and.pencil")])
                    .padding(.horizontal, 14)
                endGuide("End calls", "phone.down.fill")
            }
            toolPill("SIM & Calling Line", "simcard") { openTool(.sim) }
            callGuideFooter("System-managed calls • live state unavailable")
        }.frame(maxWidth: .infinity, minHeight: max(0, height - 26), alignment: .top)
    }
    private func toolInfoSheet(_ page: PhoneToolPage) -> some View {
        formPage(title: page.rawValue, subtitle: "System Phone availability", close: { toolInfoPage = nil }) {
            Text("Grapsee Phone does not obtain cellular call, SIM, voicemail or spam records. Use iPhone's Phone app and Settings for those features. Local warning and carrier access entries are stored only in this app.")
                .font(.subheadline).foregroundStyle(palette.muted)
            sheetOption("Phone tools", detail: "Explore available local actions", icon: "phone.circle") {
                toolInfoPage = nil; toolPath = [.tools]
            }
        }
    }
    private var voiceMailboxPage: some View {
        VStack(alignment: .leading, spacing: 13) {
            Text("Carrier counts unavailable").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
            chipStrip(["Unread", "Saved", "All Voicemails", "Transcripts", "Blocked/Spam"], selected: mailboxFilter) { mailboxFilter = $0 }
            statusCard("Carrier Voicemail Status", "Availability and greetings are managed in the system Phone app.", icon: "recordingtape", actionTitle: "Info") { toolInfoPage = .voicemail }
            toolCaption(mailboxFilter == "Saved" ? "SAVED VOICEMAILS" : mailboxFilter == "Unread" || mailboxFilter == "All Voicemails" ? "NEW VOICEMAILS" : mailboxFilter.uppercased())
            toolCard {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 12) {
                        Image(systemName: "recordingtape").font(.system(size: 22)).foregroundStyle(palette.muted)
                            .frame(width: 35, height: 35).background(palette.inset, in: Circle())
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Carrier records unavailable").font(.system(size: toolBodySize + 1, weight: .medium)).foregroundStyle(palette.ink)
                            Text("No imported voicemail messages or transcripts").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        }
                        Spacer()
                    }.padding(14)
                    rowDivider()
                    HStack {
                        Image(systemName: "waveform.slash").font(.system(size: 20)).foregroundStyle(palette.muted)
                        Text("No carrier audio is accessible.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        Spacer()
                    }.padding(12).background(palette.inset.opacity(0.45), in: RoundedRectangle(cornerRadius: 7)).padding(14)
                    toolPill("Voicemail Detail", "info.circle") { openTool(.voicemailDetail) }.padding(.horizontal, 14).padding(.bottom, 10)
                }
            }
            if mailboxFilter == "All Voicemails" || mailboxFilter == "Unread" {
                toolCaption("SAVED VOICEMAILS")
                statusCard("Saved messages unavailable", "This app cannot read or mark your carrier messages.", icon: "bookmark")
            }
            toolCaption("CARRIER ACCESS")
            toolCard {
                VStack(alignment: .leading, spacing: 7) {
                    Text("Carrier access number").font(.system(size: toolBodySize + 1, weight: .medium)).foregroundStyle(palette.ink)
                    Text(mailboxNumber.isEmpty ? "Enter a standard dialable number supplied by your carrier." : mailboxNumber)
                        .font(.system(size: toolBodySize)).foregroundStyle(palette.muted)
                    HStack {
                        toolPill(mailboxNumber.isEmpty ? "Add access number" : "Edit number", "pencil") { mailboxDraft = mailboxNumber; mailboxEditor = true }
                        if !mailboxNumber.isEmpty { toolPill("Review call", "phone.fill") { prepare(mailboxNumber) } }
                    }
                }.padding(14)
            }
        }
    }
    private var voiceDetailPage: some View {
        VStack(alignment: .leading, spacing: 14) {
            toolCard {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 12) {
                        Image(systemName: "person.crop.circle").font(.system(size: 27)).foregroundStyle(palette.muted).frame(width: 35, height: 35)
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Voicemail record unavailable").font(.system(size: toolBodySize + 1, weight: .medium)).foregroundStyle(palette.ink)
                            Text("Caller, duration and received date unavailable").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        }
                    }
                    rowDivider()
                    Text("Carrier message details remain in the system Phone app.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                }.padding(14)
            }
            toolCard {
                VStack(alignment: .leading, spacing: 10) {
                    Label("VOICEMAIL AUDIO", systemImage: "recordingtape").font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted)
                    VStack(spacing: 6) {
                        Image(systemName: "waveform.slash").font(.system(size: 29)).foregroundStyle(palette.muted)
                        Text("Playback unavailable").font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                        Text("No audio has been imported.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                    }.padding(.vertical, 16).frame(maxWidth: .infinity)
                    rowDivider()
                    Text("Playback speed, speaker, save, share and delete are managed by your system voicemail interface.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                }.padding(14)
            }
            toolCard {
                VStack(alignment: .leading, spacing: 10) {
                    Label("TRANSCRIPT", systemImage: "text.alignleft").font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted)
                    Text("No transcript available").font(.system(size: toolBodySize + 1, weight: .medium)).foregroundStyle(palette.ink)
                    Text("Grapsee Phone cannot read, generate or verify carrier voicemail transcripts.").font(.system(size: toolBodySize)).foregroundStyle(palette.muted)
                }.padding(14)
            }
            toolCaption("CALENDAR INTEGRATION")
            toolCard {
                HStack(spacing: 10) {
                    Image(systemName: "calendar").foregroundStyle(palette.muted)
                    Text("No accessible voicemail content to add to Calendar.").font(.system(size: toolBodySize)).foregroundStyle(palette.ink)
                }.padding(14)
            }
            if !mailboxNumber.isEmpty { toolPill("Review carrier access call", "phone.fill") { prepare(mailboxNumber) } }
        }
    }
    private var simPage: some View {
        VStack(alignment: .leading, spacing: 13) {
            toolCaption("DETECTED CARDS & LINES")
            statusCard("System line information unavailable", "Grapsee Phone does not read SIM, eSIM, carrier, line number, or signal information.", icon: "simcard")
            toolCaption("DEFAULT CALLING LINE")
            VStack(spacing: 0) {
                unavailableRow("Default voice line", description: "Managed in iPhone Settings > Cellular or Mobile Service, when supported.", icon: "simcard")
                rowDivider()
                unavailableRow("Choose a calling line", description: "The system Phone interface chooses the actual line. No app-level preference is applied.", icon: "phone")
            }.background(toolSurface, in: RoundedRectangle(cornerRadius: 12)).overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(toolBorder, lineWidth: 0.65) }.shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
            toolCaption("SMART ROUTING RULES")
            VStack(spacing: 0) {
                unavailableRow("Remember SIM per contact", description: "System Phone only")
                rowDivider(); unavailableRow("Work contacts rule", description: "Unavailable to this app")
                rowDivider(); unavailableRow("International roaming line", description: "Carrier and iPhone settings")
            }.background(toolSurface, in: RoundedRectangle(cornerRadius: 12)).overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(toolBorder, lineWidth: 0.65) }.shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
            toolCaption("CONTACT EXCEPTIONS")
            statusCard("System routing overrides unavailable", "App-owned contacts are separate from system contacts. Use system Phone for actual per-contact line settings.", icon: "person.crop.circle")
            toolPill("Prepare phone number", "circle.grid.3x3.fill") { toolPath = []; selectedDetail = nil; tab = 0 }
        }
    }
    private func beginWarning(_ number: String = "") {
        guard canSave else { notice = "Local storage is unavailable."; return }
        warningNumber = number; warningLabel = localWarnings[number] ?? ""; warningEditor = true
    }
    private func writeCallingTools(warnings: [String:String], mailbox: String) {
        guard canSave else { return }
        do {
            try commitSnapshot(warnings: warnings, mailbox: mailbox)
        } catch { notice = "Could not save local calling preferences. The previous values were preserved." }
    }
    private var visibleWarnings: [String] {
        localWarnings.keys.sorted().filter { number in
            warningQuery.isEmpty || number.localizedCaseInsensitiveContains(warningQuery) ||
            (localWarnings[number]?.localizedCaseInsensitiveContains(warningQuery) ?? false)
        }
    }
    private func warningRows() -> some View {
        VStack(spacing: 0) {
            if visibleWarnings.isEmpty {
                Text(localWarnings.isEmpty ? "No user-added warnings" : "No matching warnings")
                    .font(.subheadline).foregroundStyle(palette.muted).padding(14).frame(maxWidth: .infinity, alignment: .leading)
            }
            ForEach(visibleWarnings, id: \.self) { number in
                HStack(spacing: 9) {
                    Image(systemName: "exclamationmark.circle").foregroundStyle(palette.muted)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(number).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                        Text(localWarnings[number] ?? "").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                    }
                    Spacer(minLength: 0)
                    Button("Remove") {
                        var updated = localWarnings; updated.removeValue(forKey: number)
                        writeCallingTools(warnings: updated, mailbox: mailboxNumber)
                    }.font(.caption.weight(.medium)).foregroundStyle(palette.muted)
                        .padding(8).overlay { RoundedRectangle(cornerRadius: 7).strokeBorder(palette.border, lineWidth: 0.65) }
                        .buttonStyle(.plain).disabled(!canSave)
                }.padding(12)
                if number != visibleWarnings.last { rowDivider() }
            }
        }.background(toolSurface, in: RoundedRectangle(cornerRadius: 12)).overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(toolBorder, lineWidth: 0.65) }.shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
    }
    private var blockedPage: some View {
        VStack(alignment: .leading, spacing: 13) {
            VStack(spacing: 10) {
                Button { beginWarning() } label: {
                    Label("Add local warning", systemImage: "plus").font(.body.weight(.semibold)).foregroundStyle(palette.blue)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .overlay { Capsule().strokeBorder(palette.blue, lineWidth: 0.85) }
                }.buttonStyle(.plain)
                Text("This warns before a call you prepare; it does not block incoming or outgoing calls.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).multilineTextAlignment(.center)
                rowDivider()
                HStack {
                    Image(systemName: "magnifyingglass")
                    TextField("Search local warnings...", text: $warningQuery)
                        .foregroundStyle(palette.ink)
                }.font(.subheadline).foregroundStyle(palette.muted).padding(10).background(palette.inset, in: RoundedRectangle(cornerRadius: 9))
            }.padding(14).background(toolSurface, in: RoundedRectangle(cornerRadius: 12)).overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(toolBorder, lineWidth: 0.65) }.shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
            toolCaption("GLOBAL BLOCKING RULES")
            VStack(spacing: 0) {
                unavailableRow("Block unknown callers", description: "Managed by iPhone")
                rowDivider(); unavailableRow("Block identified spam & fraud", description: "System Phone and carrier capabilities")
                rowDivider(); unavailableRow("Block private / hidden numbers", description: "No system blocking access in this app")
            }.background(toolSurface, in: RoundedRectangle(cornerRadius: 12)).overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(toolBorder, lineWidth: 0.65) }.shadow(color: palette.shadow, radius: 2, x: 0, y: 1)
            toolCaption("LOCAL OUTGOING WARNINGS (\(localWarnings.count))")
            warningRows()
            statusCard("Actual blocked numbers", "Grapsee Phone cannot read or change the system's blocked contacts. Use the system Phone contact information or Settings > Blocked Contacts, as shown on your iOS version.", icon: "nosign")
        }
    }
    private var spamPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            settingsCaption("PROTECTION & IDENTIFICATION")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Caller ID & Spam Protection", description: "The system Phone app controls caller identification.")
                    rowDivider(); settingsUnavailableRow("Filter Suspected Spam Calls", description: "No incoming-call metadata or filtering access.")
                    rowDivider(); settingsUnavailableRow("Verified Business Calls", description: "No verified Grapsee directory is connected.", status: "Unavailable")
                }
            }
            settingsCaption("BLOCKING RULES")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Block Private & Hidden Numbers", description: "System Phone and carrier controls.")
                    rowDivider(); settingsUnavailableRow("Block International Robocalls", description: "No incoming-call screening entitlement.")
                    rowDivider(); settingsUnavailableRow("Auto-Send Spam to Voicemail", description: "System and carrier voicemail routing.")
                }
            }
            settingsCaption("LOCAL DATABASE & PRIVACY")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Offline Spam List", description: "No verified database or update service.", icon: "externaldrive", status: "Unavailable")
                    rowDivider(); settingsUnavailableRow("Scan Recent Call Log", description: "System Phone call logs are unavailable.", icon: "magnifyingglass", status: "Unavailable")
                    rowDivider(); localToggle("Show Local Call Warnings", detail: "Show your own number labels at outgoing call review only.", key: \.callWarningsEnabled)
                }
            }
            settingsCaption("YOUR LOCAL WARNINGS")
            warningRows()
            toolPill("Add a personal number warning", "exclamationmark.triangle") { beginWarning() }
            settingsFooter("Your personal warning list is local and not a verified spam database. No contact, call log or message data is uploaded.")
        }
    }
    private func phoneToolPage(_ tool: PhoneToolPage) -> some View {
        GeometryReader { geometry in
            ScrollViewReader { reader in
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if ![PhoneToolPage.incoming, .outgoing, .active, .conference].contains(tool) { toolHeader(tool) }
                    switch tool {
                case .account: accountPage
                case .menu: phoneMenuPage
                case .tools:
                    VStack(spacing: 8) {
                        sheetOption("Incoming Call", detail: "System call handling", icon: "phone.arrow.down.left") { activateRouteRow("Incoming Call") { openTool(.incoming) } }.id("Incoming Call")
                        sheetOption("Outgoing Call", detail: "Prepare and review a number", icon: "phone.arrow.up.right") { activateRouteRow("Outgoing Call") { openTool(.outgoing) } }.id("Outgoing Call")
                        sheetOption("Active Call", detail: "System call controls", icon: "phone.fill") { activateRouteRow("Active Call") { openTool(.active) } }.id("Active Call")
                        sheetOption("Conference Call", detail: "Carrier and Phone capabilities", icon: "person.3") { activateRouteRow("Conference Call") { openTool(.conference) } }.id("Conference Call")
                        sheetOption("Voicemail", detail: "Carrier mailbox availability", icon: "recordingtape") { activateRouteRow("Voicemail") { openTool(.voicemail) } }.id("Voicemail")
                        sheetOption("SIM & Calling Line", detail: "System-controlled calling line", icon: "simcard") { activateRouteRow("SIM & Calling Line") { openTool(.sim) } }.id("SIM & Calling Line")
                        sheetOption("Blocked Numbers", detail: "System blocking and local call warnings", icon: "nosign") { activateRouteRow("Blocked Numbers") { openTool(.blocked) } }.id("Blocked Numbers")
                        sheetOption("Caller ID & Spam", detail: "Supported privacy and identification controls", icon: "checkmark.shield") { activateRouteRow("Caller ID & Spam") { openTool(.spam) } }.id("Caller ID & Spam")
                        sheetOption("Phone Settings", detail: "Local app preferences and system capabilities", icon: "gearshape") { activateRouteRow("Phone Settings") { openTool(.settings) } }.id("Phone Settings")
                    }.padding(9).card(palette)
                case .incoming, .outgoing, .active, .conference: callStatePage(tool, height: geometry.size.height)
                case .voicemail: voiceMailboxPage
                case .voicemailDetail: voiceDetailPage
                case .sim: simPage
                case .blocked: blockedPage
                case .spam: spamPage
                case .settings: phoneSettingsPage
                case .recordings: recordingsPage
                case .forwarding: forwardingPage
                case .quickResponses: quickResponsesPage
                case .sounds: soundsPage
                case .accessibility: accessibilityPage
                case .wifiCalling: wifiCallingPage
                case .blockingSettings: blockedSettingsPage
                case .simNetwork: simNetworkPage
                case .advanced: advancedSettingsPage
                case .sip: sipPage
                case .about: aboutPhonePage
                    }
                }.padding(.horizontal, 15).padding(.vertical, inSettingsTools ? 5 : 8)
                    .frame(maxWidth: inSettingsTools ? 540 : .infinity)
                    .frame(maxWidth: .infinity)
            }.scrollDismissesKeyboard(.interactively)
                .task(id: tool) { await restoreToolAnchor(tool, reader: reader) }
            }.id(tool)
        }.background {
            if [PhoneToolPage.incoming, .outgoing, .active, .conference].contains(tool) {
                LinearGradient(colors: [toolBackground, toolCreamEnd], startPoint: .top, endPoint: .bottom).ignoresSafeArea()
            } else {
                toolBackground.ignoresSafeArea()
            }
        }
    }
    private func savePreferences(_ next: PhonePreferences) -> Bool {
        guard canSave, next.isValid else { return false }
        do {
            try commitSnapshot(settings: next)
            return true
        } catch { notice = "Could not save your settings. The previous settings are unchanged."; return false }
    }
    private func preferenceBinding(_ key: WritableKeyPath<PhonePreferences, Bool>) -> Binding<Bool> {
        Binding(get: { preferences[keyPath: key] }, set: { value in
            var next = preferences; next[keyPath: key] = value; if savePreferences(next), !next.quickRepliesEnabled { replyCopied = false }
        })
    }
    private func settingsCaption(_ title: String) -> some View {
        Text(title).font(.system(size: toolCaptionSize + 0.5, weight: .medium)).foregroundStyle(palette.muted)
            .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 14).padding(.top, 2)
    }
    private func settingsUnavailableRow(_ title: String, description: String, icon: String? = nil, status: String = "System") -> some View {
        HStack(alignment: .center, spacing: 10) {
            if let icon = icon {
                PhoneSettingsSymbol(name: icon, color: settingsIconColor).frame(width: 22, height: 21)
            }
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                Text(description).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
            }.frame(maxWidth: .infinity, alignment: .leading)
            Text(status).font(.system(size: toolCaptionSize, weight: .regular)).foregroundStyle(palette.muted)
                .padding(.vertical, 4).padding(.leading, 3)
        }.padding(.horizontal, 14).padding(.vertical, 5).frame(minHeight: 44)
            .accessibilityElement(children: .combine)
    }
    private func settingsFooter(_ message: String) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "info.circle").font(.system(size: 15, weight: .medium))
                .foregroundStyle(settingsIconColor).padding(.top, 2)
            Text(message).font(.system(size: toolCaptionSize + 0.5)).foregroundStyle(palette.muted)
                .frame(maxWidth: .infinity, alignment: .leading)
        }.padding(.horizontal, 14).padding(.vertical, 11)
            .background(settingsInset.opacity(0.65), in: RoundedRectangle(cornerRadius: 10))
            .overlay { RoundedRectangle(cornerRadius: 10).strokeBorder(toolBorder, lineWidth: 0.65) }
    }
    private func settingsHapticsControl() -> some View {
        HStack(spacing: 3) {
            ForEach(PhonePreferences.Haptics.allCases, id: \.self) { strength in
                Button {
                    var next = preferences; next.haptics = strength
                    if savePreferences(next) { keypadFeedback() }
                } label: {
                    Text(strength.rawValue).font(.system(size: toolCaptionSize, weight: .medium))
                        .foregroundStyle(preferences.haptics == strength ? Color.white : palette.ink)
                        .padding(.horizontal, 8).padding(.vertical, 6).frame(maxWidth: .infinity)
                        .background(preferences.haptics == strength ? palette.buttonBlue : Color.clear, in: Capsule())
                }.buttonStyle(.plain).disabled(!canSave).accessibilityAddTraits(preferences.haptics == strength ? [.isSelected] : [])
                    .frame(minHeight: 44)
            }
        }.padding(.horizontal, 3).background(settingsInset, in: Capsule())
            .overlay { Capsule().strokeBorder(toolBorder, lineWidth: 0.65) }
    }
    private func localToggle(_ title: String, detail: String, key: WritableKeyPath<PhonePreferences, Bool>) -> some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text(title).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                Text(detail).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
            }
            Spacer(minLength: 4)
            Toggle(title, isOn: preferenceBinding(key)).labelsHidden()
                .toggleStyle(SwitchToggleStyle(tint: palette.buttonBlue))
                .scaleEffect(0.85).frame(width: 51, height: 44)
                .accessibilityLabel(title).disabled(!canSave)
        }.padding(.horizontal, 14).frame(minHeight: 44)
    }
    private func settingsRow(_ title: String, _ detail: String, icon: String, action: @escaping () -> Void) -> some View {
        Button { activateRouteRow(title, action: action) } label: {
            HStack(spacing: 10) {
                PhoneSettingsSymbol(name: icon, color: settingsIconColor).frame(width: 21, height: 21)
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                    Text(detail).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                }
                Spacer(minLength: 3)
                Image(systemName: "chevron.right").font(.system(size: 12, weight: .medium)).foregroundStyle(palette.muted.opacity(0.65))
            }.padding(.horizontal, 14).padding(.vertical, 3).frame(minHeight: 44)
                .contentShape(Rectangle())
        }.buttonStyle(PhoneSoftPressStyle()).id(title)
    }
    private struct SettingsEntry {
        let title: String
        let detail: String
        let icon: String
        let page: PhoneToolPage?
    }
    private func settingsGroup(_ name: String, rows: [SettingsEntry]) -> some View {
        let shown = rows.filter { settingsSearch.isEmpty || $0.title.localizedCaseInsensitiveContains(settingsSearch) || $0.detail.localizedCaseInsensitiveContains(settingsSearch) }
        return Group {
            if !shown.isEmpty {
                settingsCaption(name)
                toolCard {
                    VStack(spacing: 0) {
                        ForEach(shown.indices, id: \.self) { i in
                            let row = shown[i]
                            settingsRow(row.title, row.detail, icon: row.icon) {
                                if let page = row.page { openTool(page) } else { settingsInfo = row.title }
                            }
                            if i != shown.count - 1 { rowDivider() }
                        }
                    }
                }
            }
        }
    }
    private var appVersion: String {
        let marketing = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "Unknown"
        let build = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "Unknown"
        return "Version " + marketing + " • Build " + build
    }
    private var phoneSettingsPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            if settingsSearchVisible {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass").foregroundStyle(palette.muted)
                    TextField("Search settings...", text: $settingsSearch).font(.body).foregroundStyle(palette.ink).focused($settingsSearchFocused).submitLabel(.search).onSubmit { settingsSearchFocused = false }
                    if !settingsSearch.isEmpty { Button { settingsSearch = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(palette.muted) }.buttonStyle(.plain).accessibilityLabel("Clear search") }
                }.padding(12).background(palette.inset, in: RoundedRectangle(cornerRadius: 9))
            }
            toolCard {
                Button { openTool(.account) } label: {
                    HStack(spacing: 11) {
                        Image(systemName: "person.crop.circle.fill").font(.system(size: 27)).foregroundStyle(settingsIconColor)
                            .frame(width: 29, height: 29).background(settingsInset, in: Circle())
                        VStack(alignment: .leading, spacing: 3) {
                            Text(myCard.name.isEmpty ? "Phone profile • Local only" : myCard.name).font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                            Text("My Card • No account sync").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        }
                        Spacer(minLength: 0)
                        Image(systemName: "chevron.right").font(.system(size: 12)).foregroundStyle(settingsIconColor)
                    }.padding(.horizontal, 13).padding(.vertical, 10).frame(minHeight: 52)
                }.buttonStyle(.plain).accessibilityLabel("Account & Settings")
            }
            settingsGroup("CALLING & NETWORK", rows: [
                SettingsEntry(title: "SIM & Network", detail: "System calling line, mobile data and network", icon: "simcard", page: .simNetwork),
                SettingsEntry(title: "Call Forwarding & Waiting", detail: "Carrier and iPhone settings", icon: "phone.arrow.up.right", page: .forwarding),
                SettingsEntry(title: "Voicemail & Transcripts", detail: "Carrier voicemail availability", icon: "recordingtape", page: .voicemail),
                SettingsEntry(title: "Wi-Fi Calling", detail: "System and carrier-controlled", icon: "wifi", page: .wifiCalling)
            ])
            settingsGroup("SECURITY & SPAM", rows: [
                SettingsEntry(title: "Caller ID & Spam Protection", detail: "System limitations and local warnings", icon: "shield", page: .spam),
                SettingsEntry(title: "Blocked Numbers", detail: "\(localWarnings.count) local warnings • Device blocking separate", icon: "nosign", page: .blockingSettings),
                SettingsEntry(title: "Call Recordings", detail: "System recording availability", icon: "mic", page: .recordings)
            ])
            settingsGroup("SOUNDS & INTERFACE", rows: [
                SettingsEntry(title: "Sounds & Vibration", detail: "Local keypad haptics and system audio", icon: "bell", page: .sounds),
                SettingsEntry(title: "Accessibility", detail: "Large keypad controls and system options", icon: "figure.stand", page: .accessibility),
                SettingsEntry(title: "Quick Responses", detail: "Edit and copy local reply templates", icon: "message", page: .quickResponses)
            ])
            settingsGroup("ABOUT", rows: [
                SettingsEntry(title: "About Grapsee Phone", detail: appVersion, icon: "info.circle", page: .about),
                SettingsEntry(title: "Advanced / Diagnostics", detail: "Local preferences, SIP availability and diagnostics", icon: "gearshape", page: .advanced)
            ])
            settingsGroup("PHONE SETUP", rows: [
                SettingsEntry(title: "Default Phone & Permissions", detail: "System Phone and calling availability", icon: "phone.circle", page: nil),
                SettingsEntry(title: "Local-First Policy", detail: "On-device data and explicit system handoff", icon: "lock", page: nil)
            ])
            Text("Grapsee Phone • Local-first call preparation").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).frame(maxWidth: .infinity)
        }
    }
    private var recordingsPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Auto-Record Calls", description: "Cellular recording is unavailable.", status: "Unavailable")
                    rowDivider(); settingsUnavailableRow("Record All Contacts", description: "No recording rule access.", status: "Unavailable")
                    rowDivider(); settingsUnavailableRow("Audio Storage", description: "No call audio is stored by this app.", status: "None stored")
                }
            }
            chipStrip(["All", "Favorites", "Unsaved", "Transcribed", "Star / Flagged"], selected: recordingFilter) { recordingFilter = $0 }
            settingsCaption(recordingFilter == "All" ? "RECENT RECORDINGS" : recordingFilter.uppercased())
            toolCard {
                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 12) {
                        Image(systemName: "waveform.slash").font(.system(size: 22)).frame(width: 37, height: 37)
                            .foregroundStyle(palette.muted).background(palette.inset, in: Circle())
                        VStack(alignment: .leading, spacing: 4) {
                            Text("No accessible recordings").font(.system(size: toolBodySize + 1, weight: .medium)).foregroundStyle(palette.ink)
                            Text("No carrier recordings or transcripts are imported.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        }
                    }
                    Divider()
                    HStack(spacing: 8) {
                        Image(systemName: "waveform.slash").font(.system(size: 19)).foregroundStyle(palette.muted)
                        Text("No imported audio or playback timeline").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        Spacer()
                    }.padding(11).frame(maxWidth: .infinity, minHeight: 46, alignment: .leading)
                        .background(settingsInset, in: RoundedRectangle(cornerRadius: 8))
                        .overlay { RoundedRectangle(cornerRadius: 8).strokeBorder(toolBorder, lineWidth: 0.65) }
                    Text("For supported recording features, use the iPhone Phone app. Follow relevant local law and obtain any required consent.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                }.padding(14)
            }
            if recordingFilter == "All" {
                settingsCaption("LAST WEEK")
                statusCard("Carrier recordings not accessible", "No dated recording records are available to show.", icon: "calendar")
            }
            settingsFooter("No audio access or recording permission is requested by Grapsee Phone.")
        }
    }
    private var forwardingPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack(spacing: 5) {
                Label("System calling line", systemImage: "simcard")
                    .font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                    .frame(maxWidth: .infinity, minHeight: 39)
                Button { openTool(.sim) } label: {
                    Text("Line info").font(.system(size: toolBodySize, weight: .semibold)).foregroundStyle(.white)
                        .frame(maxWidth: .infinity, minHeight: 32)
                        .background(palette.buttonBlue, in: RoundedRectangle(cornerRadius: 8))
                }.buttonStyle(.plain).frame(minHeight: 44)
            }.padding(4).background(settingsInset, in: RoundedRectangle(cornerRadius: 12))
                .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(toolBorder, lineWidth: 0.65) }
            settingsCaption("CALL WAITING")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Call Waiting", description: "Use iPhone Settings > Apps > Phone > Call Waiting, when supported.")
                    rowDivider(); settingsUnavailableRow("Play Call Waiting Tone", description: "System or carrier audio, not app controlled.")
                }
            }
            settingsCaption("CALL FORWARDING")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Always Forward", description: "Manage in Phone settings, if supported.", icon: "arrow.turn.up.right")
                    rowDivider(); settingsUnavailableRow("Forward When Busy", description: "Carrier-controlled conditional forwarding.", icon: "arrow.turn.up.right")
                    rowDivider(); settingsUnavailableRow("Forward When Unanswered", description: "Contact your carrier for supported routing.", icon: "arrow.turn.up.right")
                    rowDivider(); settingsUnavailableRow("Forward When Unreachable", description: "Carrier and cellular service decide routing.", icon: "arrow.turn.up.right")
                }
            }
            settingsCaption("VOICEMAIL ROUTING")
            toolCard {
                VStack(alignment: .leading, spacing: 0) {
                    settingsRow("Carrier access number", mailboxNumber.isEmpty ? "Not configured • local callback only" : mailboxNumber + " • local callback only", icon: "recordingtape") { openTool(.voicemail) }
                    rowDivider()
                    settingsUnavailableRow("Ringtone Duration Before Forwarding", description: "No carrier routing configuration is accessible.")
                }
            }
            settingsCaption("CARRIER STATUS")
            statusCard("Carrier status unknown", "No forwarding or waiting settings have been queried or changed.", icon: "info.circle")
            settingsFooter("Actual forwarding is set in Phone settings or by your carrier. Charges may apply.")
        }
    }
    private func beginReplyEdit(_ index: Int?) {
        guard canSave else { notice = "Local storage is unavailable."; return }
        replyIndex = index
        replyDraft = index.flatMap { preferences.replies.indices.contains($0) ? preferences.replies[$0] : nil } ?? ""
        replyEditor = true
    }
    private func moveReply(_ index: Int, _ delta: Int) {
        var next = preferences
        if next.moveReply(at: index, by: delta) { _ = savePreferences(next) }
    }
    private func copyReply(_ index: Int) {
        guard canSave, preferences.quickRepliesEnabled, preferences.replies.indices.contains(index) else { return }
        UIPasteboard.general.setItems([["public.utf8-plain-text": preferences.replies[index]]], options: [.localOnly: true, .expirationDate: Date().addingTimeInterval(300)])
        replyCopied = true
    }
    private var quickResponsesPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            toolCard {
                VStack(spacing: 0) {
                    HStack(alignment: .top, spacing: 12) {
                        PhoneSettingsSymbol(name: "quick", color: settingsIconColor).frame(width: 25, height: 24)
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Quick reply templates").font(.system(size: toolBodySize + 1, weight: .semibold)).foregroundStyle(palette.ink)
                            Text("Copy a template for manual use. iPhone handles incoming calls; nothing is sent automatically.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                        }
                        Spacer(minLength: 0)
                    }.padding(.horizontal, 14).padding(.vertical, 10)
                    rowDivider()
                    localToggle("Enable Quick Replies", detail: "Allow copying your local templates.", key: \.quickRepliesEnabled)
                }
            }
            settingsCaption("QUICK REPLY TEMPLATES")
            toolCard {
                VStack(spacing: 0) {
                    if preferences.replies.isEmpty { Text("No templates yet").font(.system(size: toolBodySize)).foregroundStyle(palette.muted).padding(14) }
                    ForEach(preferences.replies.indices, id: \.self) { index in
                        HStack(spacing: 6) {
                            Button { replyReorderIndex = index } label: {
                                PhoneSettingsSymbol(name: "reorder", color: palette.muted)
                                    .frame(width: 44, height: 44).contentShape(Rectangle())
                            }.disabled(!canSave).accessibilityLabel("Reorder response")
                            Button { copyReply(index) } label: {
                                Text(preferences.replies[index]).font(.system(size: toolBodySize + 0.5)).foregroundStyle(palette.ink)
                                    .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading).contentShape(Rectangle())
                            }.buttonStyle(.plain).disabled(!preferences.quickRepliesEnabled || !canSave)
                                .accessibilityLabel("Copy response: " + preferences.replies[index])
                                .accessibilityAction(named: Text("Move earlier")) { moveReply(index, -1) }
                                .accessibilityAction(named: Text("Move later")) { moveReply(index, 1) }
                            Button { beginReplyEdit(index) } label: { PhoneSettingsSymbol(name: "pencil", color: settingsIconColor).frame(width: 44, height: 44) }
                                .disabled(!canSave).accessibilityLabel("Edit response")
                        }.buttonStyle(.plain).foregroundStyle(settingsIconColor).padding(.horizontal, 8)
                        rowDivider()
                    }
                    if replyCopied { Text("Copied locally. Paste it in the app you choose.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.blue).padding(9) }
                    Button { beginReplyEdit(nil) } label: {
                        Label("Add Custom Response", systemImage: "plus").font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.blue)
                            .frame(maxWidth: .infinity, minHeight: 44).overlay { Capsule().strokeBorder(toolBorder, lineWidth: 0.65) }
                    }.buttonStyle(.plain).disabled(!canSave || preferences.replies.count >= PhonePreferences.maximumReplies).padding(.horizontal, 14).padding(.vertical, 8)
                }
            }
            settingsCaption("SMART RESPONSES & AUTOMATION")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Smart Reply Recommendations", description: "No call, message or Calendar data is read for suggestions.")
                    rowDivider(); settingsUnavailableRow("Auto-Send on Repeated Decline", description: "No automatic sending in this app.")
                    rowDivider(); settingsUnavailableRow("Default SIM for Text Replies", description: "Selected in system Messages.")
                }
            }
            settingsCaption("TRIGGER GESTURES")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Swipe Up on Incoming Call", description: "System Phone controls incoming call gestures.")
                    rowDivider(); settingsUnavailableRow("Flip to Silence & Text", description: "No system call or gesture access.")
                }
            }
        }
    }
    private var replyEditSheet: some View {
        formPage(title: replyIndex == nil ? "Add Custom Response" : "Edit Response", subtitle: "Saved on this device only. Up to 280 characters.", close: { replyEditor = false }, primary: {
            var next = preferences
            guard next.saveReply(replyDraft, at: replyIndex) else { notice = "Enter a nonempty response of up to 280 characters."; return }
            if savePreferences(next) { replyEditor = false; replyCopied = false }
        }) {
            TextEditor(text: $replyDraft).font(.body).foregroundStyle(palette.ink).scrollContentBackground(.hidden)
                .padding(8).frame(minHeight: 120).background(palette.inset, in: RoundedRectangle(cornerRadius: 12))
                .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: 0.65) }.accessibilityLabel("Response text")
            if let index = replyIndex {
                Button("Delete Response", role: .destructive) {
                    var next = preferences
                    if next.removeReply(at: index), savePreferences(next) { replyEditor = false }
                }.font(.subheadline).frame(minHeight: 44)
            }
        }
    }
    private var soundsPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            settingsCaption("RINGING")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Primary Ringtone", description: "Manage in Sounds & Haptics.", icon: "bell")
                    rowDivider(); settingsUnavailableRow("Additional Line Ringtone", description: "If supported by iPhone; no SIM labels detected.", icon: "bell")
                    rowDivider(); settingsUnavailableRow("Ring Volume", description: "Adjust in system Sounds & Haptics.", icon: "speaker.wave.2")
                    rowDivider(); settingsUnavailableRow("Vibrate on Ring", description: "System ringing and haptics.")
                }
            }
            settingsCaption("SYSTEM & CALL AUDIO")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Keypad Tones", description: "System call DTMF tones are not produced by this app.")
                    rowDivider(); settingsUnavailableRow("Call Waiting Chime", description: "Managed by the system Phone app.")
                    rowDivider()
                    VStack(alignment: .leading, spacing: 4) {
                        ViewThatFits(in: .horizontal) {
                            HStack(spacing: 6) {
                                Text("Haptic Feedback Strength").font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                                settingsHapticsControl().frame(width: 160)
                            }
                            VStack(alignment: .leading, spacing: 6) {
                                Text("Haptic Feedback Strength").font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                                settingsHapticsControl()
                            }
                        }
                        Text("Local feedback when tapping the Grapsee keypad.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                    }.padding(.horizontal, 14).padding(.vertical, 8)
                    rowDivider(); settingsUnavailableRow("Dialpad Audio Route", description: "System Phone controls audio routing.")
                }
            }
            settingsCaption("DO NOT DISTURB & SILENCE")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Flip to Silence", description: "Incoming call audio is managed by iOS.")
                    rowDivider(); settingsUnavailableRow("Ring During Active Call", description: "Managed by the system and carrier.")
                }
            }
            settingsFooter("Local keypad haptics are saved in this app. They do not change system call audio.")
        }
    }
    private var accessibilityPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            settingsCaption("REAL-TIME TEXT & CAPTIONS")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Live Call Captions", description: "Use iPhone accessibility features where supported. No call audio is read by Grapsee.")
                    rowDivider(); settingsUnavailableRow("TTY/RTT Mode", description: "Settings > Accessibility > RTT/TTY, where available.")
                    rowDivider(); settingsUnavailableRow("Real-Time Transcription Language", description: "No call transcription service configured.")
                }
            }
            settingsCaption("AUDIO & HEARING")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Hearing Aid Compatibility", description: "Use iPhone Accessibility settings.")
                    rowDivider(); settingsUnavailableRow("Mono Audio for Calls", description: "System Accessibility > Audio & Visual.")
                    rowDivider(); settingsUnavailableRow("Enhance Voice Clarity", description: "System and device audio options.")
                }
            }
            settingsCaption("VISUAL & INTERACTION")
            toolCard {
                VStack(spacing: 0) {
                    localToggle("Large Dialpad Buttons", detail: "Larger keys and type in this app's keypad.", key: \.largeKeypad)
                    rowDivider(); settingsUnavailableRow("Flash on Incoming Call", description: "System flash notification accessibility settings.")
                    rowDivider(); settingsUnavailableRow("Hold to Answer", description: "System Phone handles incoming call actions.")
                }
            }
            settingsFooter("This app supports system text scaling and local keypad sizing. It does not process call audio.")
        }
    }
    private var wifiCallingPage: some View {
        VStack(alignment: .leading, spacing: 9) {
            settingsCaption("SIM LINE SELECTION")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Primary Line", description: "Set Wi-Fi Calling in Cellular / Mobile Service, when supported.", icon: "simcard", status: "Unknown")
                    rowDivider(); settingsUnavailableRow("Additional Line", description: "Line count, status and carrier are unavailable.", icon: "simcard", status: "Unknown")
                }
            }
            settingsCaption("CALLING PREFERENCE")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Wi-Fi Preferred", description: "Carrier and iPhone decide how calls are routed.", icon: "circle.dashed", status: "Unknown")
                    rowDivider(); settingsUnavailableRow("Cellular Preferred", description: "System-managed preference.", icon: "circle.dashed", status: "Unknown")
                    rowDivider(); settingsUnavailableRow("Wi-Fi Only", description: "No app-level Wi-Fi calling control.", icon: "circle.dashed", status: "Unknown")
                }
            }
            settingsCaption("NETWORK & AVAILABILITY")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Current Network", description: "Network name and signal are not inspected.", icon: "wifi", status: "Unknown")
                    rowDivider(); settingsUnavailableRow("IMS Registration Status", description: "Carrier provisioning not accessible.", icon: "checkmark.shield", status: "Unknown")
                    rowDivider(); settingsUnavailableRow("Wi-Fi Call Quality", description: "Quality and latency not measured.", icon: "phone", status: "Unknown")
                }
            }
            settingsFooter("Wi-Fi Calling depends on carrier provisioning and iPhone support. Use system Phone settings, not this app, for emergency calling.")
        }
    }
    // Settings variant: distinct route from the earlier full blocked-number tool.
    // All artboards are 756×1344; normalized at 390pt: 14.4pt gutters,
    // 49–55pt rows, 12pt card radius, 0.65pt edges, 30pt icon badge.
    private var blockedSettingsPage: some View {
        VStack(alignment: .leading, spacing: 10) {
            settingsCaption("GLOBAL BLOCKING RULES")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Unknown Callers", description: "Manage incoming caller screening in system Phone settings.", status: "System")
                    rowDivider()
                    settingsUnavailableRow("Block Messages Too", description: "This app cannot block or filter SMS.", status: "System")
                }
            }
            settingsCaption("LOCAL NUMBER WARNINGS (\(localWarnings.count))")
            toolCard {
                VStack(spacing: 0) {
                    if localWarnings.isEmpty {
                        HStack(spacing: 12) {
                            Image(systemName: "nosign").font(.system(size: 19)).foregroundStyle(settingsIconColor)
                                .frame(width: 30, height: 30).background(settingsInset, in: Circle())
                            VStack(alignment: .leading, spacing: 4) {
                                Text("No local warnings yet").font(.system(size: toolBodySize + 1, weight: .medium)).foregroundStyle(palette.ink)
                                Text("Add a warning for a number you enter.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                            }
                            Spacer(minLength: 0)
                        }.padding(14).frame(minHeight: 55)
                    }
                    ForEach(localWarnings.keys.sorted(), id: \.self) { number in
                        HStack(spacing: 12) {
                            Image(systemName: "nosign").font(.system(size: 18)).foregroundStyle(settingsIconColor)
                                .frame(width: 30, height: 30).background(settingsInset, in: Circle())
                            VStack(alignment: .leading, spacing: 4) {
                                Text(number).font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                                Text(localWarnings[number] ?? "").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                            }
                            Spacer(minLength: 0)
                            Button("Remove") {
                                var updated = localWarnings; updated.removeValue(forKey: number)
                                writeCallingTools(warnings: updated, mailbox: mailboxNumber)
                            }.font(.system(size: toolCaptionSize + 0.5, weight: .medium)).foregroundStyle(palette.blue)
                                .padding(.horizontal, 9).padding(.vertical, 6)
                                .overlay { RoundedRectangle(cornerRadius: 7).strokeBorder(toolBorder, lineWidth: 0.65) }
                                .frame(minHeight: 44).buttonStyle(.plain).disabled(!canSave)
                        }.padding(.horizontal, 14).padding(.vertical, 7).frame(minHeight: 55)
                        if number != localWarnings.keys.sorted().last { rowDivider() }
                    }
                    rowDivider()
                    settingsRow("Add local warning", "Shown only at outgoing call review", icon: "plus.circle") { beginWarning() }
                }
            }
            settingsFooter("Local-only privacy • These personal warnings do not block callers or messages, sync with Contacts, or change the iPhone system blocklist.")
            toolPill("Open full warning list", "magnifyingglass") { openTool(.blocked) }
        }
    }
    private var simNetworkPage: some View {
        VStack(alignment: .leading, spacing: 10) {
            settingsCaption("SIM CARDS")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("SIM / eSIM lines", description: "SIM count, carrier and line numbers cannot be read.", icon: "simcard", status: "Unknown")
                    rowDivider()
                    settingsUnavailableRow("Line status", description: "Manage installed lines in Settings > Cellular or Mobile Service.", icon: "simcard", status: "System")
                }
            }
            settingsCaption("DEFAULT CALLING & DATA")
            toolCard {
                VStack(spacing: 0) {
                    settingsRow("Default Calling SIM", "System-controlled line selection", icon: "phone") { openTool(.sim) }
                    rowDivider()
                    settingsUnavailableRow("Default SMS SIM", description: "Selected in system Messages.", icon: "message", status: "System")
                    rowDivider()
                    settingsUnavailableRow("Mobile Data", description: "System cellular subscription settings.", icon: "antenna.radiowaves.left.and.right", status: "System")
                }
            }
            settingsCaption("NETWORK & CARRIER")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Preferred Network Type", description: "Manage in iPhone Cellular settings.", icon: "cellularbars", status: "System")
                    rowDivider()
                    settingsUnavailableRow("VoLTE / HD Calls", description: "Network and supported carrier determine availability.", icon: "phone", status: "Unknown")
                    rowDivider()
                    settingsUnavailableRow("Data Roaming", description: "iPhone and carrier configuration.", icon: "airplane", status: "System")
                    rowDivider()
                    settingsUnavailableRow("Carrier Selection", description: "No mobile network or operator information is inspected.", icon: "antenna.radiowaves.left.and.right", status: "Unknown")
                }
            }
            settingsFooter("Local-only privacy • No SIM profiles, network type, carrier credentials, or roaming status are read or changed by Grapsee Phone.")
        }
    }
    private var deviceArchitecture: String {
        #if arch(arm64)
        let architecture = "ARM64"
        #elseif arch(x86_64)
        let architecture = "x86_64"
        #else
        let architecture = "Other"
        #endif
        #if targetEnvironment(simulator)
        return architecture + " • Simulator"
        #else
        return architecture
        #endif
    }
    private var appSystemVersion: String { "iOS " + UIDevice.current.systemVersion }
    private var exportSettingsText: String {
        // Explicit allowlist: do not serialize saved contacts, notes, replies, identifiers,
        // personal warning labels, mailbox access number, or any system call history.
        let payload: [String:Any] = [
            "format": "Grapsee Phone non-personal settings v1",
            "app_version": appVersion,
            "platform": appSystemVersion,
            "architecture": deviceArchitecture,
            "quick_replies_enabled": preferences.quickRepliesEnabled,
            "keypad_haptics": preferences.haptics.rawValue,
            "large_keypad": preferences.largeKeypad,
            "local_call_warnings_enabled": preferences.callWarningsEnabled,
            "system_call_log_access": false,
            "sip_stack_available": false,
            "carrier_settings_control": false
        ]
        guard let bytes = try? JSONSerialization.data(withJSONObject: payload, options: [.prettyPrinted, .sortedKeys]),
              let result = String(data: bytes, encoding: .utf8) else { return "Settings export unavailable" }
        return result
    }
    private var advancedSettingsPage: some View {
        VStack(alignment: .leading, spacing: 10) {
            settingsCaption("CALLING & DIALER ADVANCED")
            toolCard {
                VStack(spacing: 0) {
                    settingsRow("SIP / Internet Calling Accounts", "VoIP capability information", icon: "circle.grid.3x3.fill") { openTool(.sip) }
                    rowDivider()
                    settingsUnavailableRow("Show My Caller ID", description: "Controlled by the system Phone app and carrier.", icon: "person.crop.square", status: "System")
                    rowDivider()
                    settingsUnavailableRow("Assisted Dialing", description: "Numbers are never automatically assigned a country code.", icon: "phone.arrow.down.left", status: "Manual only")
                    rowDivider()
                    settingsUnavailableRow("Auto-Redial", description: "Calls are never automatically retried.", icon: "arrow.triangle.2.circlepath", status: "Unavailable")
                }
            }
            settingsCaption("CARRIER SERVICES")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("SIM Toolkit (STK)", description: "Carrier-provided features managed by iPhone.", icon: "simcard", status: "System")
                    rowDivider()
                    settingsUnavailableRow("Cell Broadcasts", description: "Emergency and public safety alerts use device settings.", icon: "antenna.radiowaves.left.and.right", status: "System")
                    rowDivider()
                    settingsUnavailableRow("Fixed Dialing Numbers (FDN)", description: "Carrier/SIM restrictions are not accessible here.", icon: "lock.rectangle", status: "Unavailable")
                }
            }
            settingsCaption("DIAGNOSTICS & SYSTEM")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Call Quality Diagnostics", description: "No cellular or VoIP audio, jitter or latency is measured.", icon: "speedometer", status: "Unavailable")
                    rowDivider()
                    ShareLink(item: exportSettingsText) {
                        HStack(spacing: 10) {
                            Image(systemName: "doc.text").font(.system(size: 19)).foregroundStyle(settingsIconColor).frame(width: 23)
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Export non-personal settings").font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                                Text("Share non-personal preferences only; call log unavailable.").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                            }
                            Spacer(minLength: 0)
                            Image(systemName: "square.and.arrow.up").font(.system(size: 15)).foregroundStyle(settingsIconColor)
                        }.frame(minHeight: 44).padding(.horizontal, 14).padding(.vertical, 5).contentShape(Rectangle())
                    }.buttonStyle(.plain)
                    rowDivider()
                    settingsRow("Reset Phone Settings", "Restore this app’s local interface preferences", icon: "arrow.counterclockwise") {
                        if canSave { resetSettingsConfirm = true } else { notice = "Local settings storage is unavailable." }
                    }
                }
            }
            if !advancedStatus.isEmpty {
                Text(advancedStatus).font(.system(size: toolCaptionSize)).foregroundStyle(palette.blue)
                    .accessibilityLabel(advancedStatus)
            }
            settingsFooter("Local-only privacy • No SIP credentials, audio diagnostics, call logs or contact information are collected. Export includes only the non-personal version and preference values.")
        }
    }
    private var resetSettingsSheet: some View {
        tactileSheet(title: "Reset Phone Settings?", subtitle: "Review what will be restored to defaults.", close: { resetSettingsConfirm = false }) {
            Text("Reset quick-response templates (including custom replies), keypad haptics, button size and the local warning display switch.")
                .font(.subheadline).foregroundStyle(palette.ink)
            Text("Saved contacts, My Card, favorites, speed dial, notes, number warnings, carrier access number and system iPhone settings are not deleted or changed.")
                .font(.footnote).foregroundStyle(palette.muted)
            Button(role: .destructive) {
                if savePreferences(PhonePreferences()) {
                    resetSettingsConfirm = false
                    advancedStatus = "Local interface preferences restored to defaults."
                }
            } label: {
                Text("Reset local settings").font(.body.weight(.semibold)).foregroundStyle(.white)
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .background(Color(red: 0.65, green: 0.16, blue: 0.15), in: RoundedRectangle(cornerRadius: 12))
            }.buttonStyle(.plain).disabled(!canSave)
        }
    }
    private var sipPage: some View {
        VStack(alignment: .leading, spacing: 10) {
            statusCard("Internet & VoIP Calling (SIP)", "No SIP calling engine is included in this build. No SIP account credentials or network connections are requested.", icon: "phone.arrow.up.right")
            settingsCaption("CONFIGURED ACCOUNTS")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("No SIP accounts supported", description: "This app cannot register with SIP servers.", icon: "person.crop.circle", status: "Unavailable")
                }
            }
            toolPill("SIP account availability", "plus.circle") { settingsInfo = "SIP accounts" }.frame(maxWidth: .infinity)
            settingsCaption("CALL ROUTING PREFERENCES")
            toolCard {
                VStack(spacing: 0) {
                    settingsRow("Outgoing Call Routing", "Review number and hand off to system Phone", icon: "circle.grid.3x3.fill") { toolPath = []; selectedDetail = nil; tab = 0 }
                    rowDivider()
                    settingsUnavailableRow("SIP Network Preference", description: "No Internet calling transport configured.", icon: "globe", status: "Unavailable")
                    rowDivider()
                    settingsUnavailableRow("Use SIP for International Calls", description: "International number review uses system Phone only.", icon: "phone.arrow.up.right", status: "Unavailable")
                }
            }
            settingsCaption("ADVANCED SIP SETTINGS")
            toolCard {
                VStack(spacing: 0) {
                    settingsUnavailableRow("Receive Incoming SIP Calls", description: "No background registration or VoIP service.", status: "Unavailable")
                    rowDivider()
                    settingsUnavailableRow("SIP Transport Protocol", description: "No SIP transport implemented.", status: "Unavailable")
                    rowDivider()
                    settingsUnavailableRow("Audio Codecs Priority", description: "No SIP media engine or codecs configured.", status: "Unavailable")
                }
            }
            settingsFooter("Local-only security • No SIP account passwords or audio streams are stored or transmitted by this app.")
        }
    }
    private var actualAppIcon: UIImage? {
        guard let icons = Bundle.main.object(forInfoDictionaryKey: "CFBundleIcons") as? [String:Any],
              let primary = icons["CFBundlePrimaryIcon"] as? [String:Any],
              let names = primary["CFBundleIconFiles"] as? [String] else { return nil }
        return names.reversed().compactMap { UIImage(named: $0) }.first
    }
    private func aboutValueRow(_ title: String, detail: String, value: String) -> some View {
        HStack(alignment: .top, spacing: 10) {
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.system(size: toolBodySize + 0.5, weight: .medium)).foregroundStyle(palette.ink)
                Text(detail).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
            }
            Spacer(minLength: 5)
            Text(value).font(.system(size: toolBodySize)).foregroundStyle(palette.muted)
                .multilineTextAlignment(.trailing)
        }.padding(.horizontal, 14).padding(.vertical, 10).frame(minHeight: 45)
    }
    private var aboutPhonePage: some View {
        VStack(alignment: .leading, spacing: 10) {
            toolCard {
                HStack(alignment: .center, spacing: 16) {
                    Group {
                        if let icon = actualAppIcon {
                            Image(uiImage: icon).resizable().scaledToFit()
                        } else {
                            Image(systemName: "phone.fill").font(.system(size: 29, weight: .medium)).foregroundStyle(palette.buttonBlue)
                        }
                    }.frame(width: 63, height: 63)
                        .background(settingsInset, in: RoundedRectangle(cornerRadius: 15))
                        .clipShape(RoundedRectangle(cornerRadius: 15))
                        .overlay { RoundedRectangle(cornerRadius: 15).strokeBorder(toolBorder, lineWidth: 0.65) }
                    VStack(alignment: .leading, spacing: 5) {
                        Text("Grapsee Phone").font(.system(size: toolHeaderSize + 1, weight: .semibold)).foregroundStyle(palette.ink)
                        Text(appVersion).font(.system(size: toolCaptionSize + 0.5)).foregroundStyle(palette.muted)
                        ViewThatFits(in: .horizontal) {
                            HStack(spacing: 5) {
                                Text("Source preview").font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted)
                                    .padding(.horizontal, 8).padding(.vertical, 6).background(settingsInset, in: Capsule())
                                toolPill("Release info", "info.circle") { settingsInfo = "Release information" }
                            }
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Source preview").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                                toolPill("Release info", "info.circle") { settingsInfo = "Release information" }
                            }
                        }
                    }
                    Spacer(minLength: 0)
                }.padding(14).frame(minHeight: 99)
            }
            settingsCaption("SOFTWARE & SYSTEM INFO")
            toolCard {
                VStack(spacing: 0) {
                    aboutValueRow("App Version", detail: "Installed application bundle", value: appVersion)
                    rowDivider()
                    aboutValueRow("Build Date", detail: "Signature not verified by this app", value: "Not embedded")
                    rowDivider()
                    aboutValueRow("Device Architecture", detail: deviceArchitecture, value: appSystemVersion)
                }
            }
            settingsCaption("LEGAL & LICENSES")
            toolCard {
                VStack(spacing: 0) {
                    settingsRow("Privacy Policy", "Local data and explicit system handoff", icon: "shield") { settingsInfo = "Privacy Policy" }
                    rowDivider()
                    settingsRow("Terms of Service", "Source preview terms availability", icon: "doc.text") { settingsInfo = "Terms of Service" }
                    rowDivider()
                    settingsRow("Open Source Licenses", "Public source and build-tool notices", icon: "chevron.left.forwardslash.chevron.right") { settingsInfo = "Open Source Licenses" }
                    rowDivider()
                    settingsRow("Regulatory & Compliance", "No certification claim for this preview", icon: "checkmark.seal") { settingsInfo = "Regulatory & Compliance" }
                }
            }
            settingsCaption("SUPPORT & FEEDBACK")
            toolCard {
                VStack(spacing: 0) {
                    settingsRow("Report an Issue / Send Feedback", "Open public project issues (no automatic report)", icon: "questionmark.bubble") { settingsInfo = "Support & Feedback" }
                    rowDivider()
                    settingsRow("Rate Grapsee Phone", "No verified App Store listing", icon: "star") { settingsInfo = "Rate Grapsee Phone" }
                }
            }
            Text("Grapsee Phone • Development source preview").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).frame(maxWidth: .infinity)
        }
    }
    private func settingsInformationSheet(_ title: String) -> some View {
        formPage(title: title, subtitle: appVersion, close: { settingsInfo = nil }) {
            switch title {
            case "Advanced / Diagnostics", "Advanced Settings":
                Text("Local saved numbers: \(lines.count) • Local warnings: \(localWarnings.count)").font(.subheadline).foregroundStyle(palette.ink)
                Text("No SIP accounts, IMS status, call recording, directory lookup or remote diagnostics are configured.").font(.subheadline).foregroundStyle(palette.muted)
            case "SIP accounts":
                Text("This build has no SIP stack. It cannot register accounts, request SIP passwords, receive VoIP calls or route audio.").font(.subheadline).foregroundStyle(palette.ink)
            case "Release information":
                Text("The installed bundle reports the version shown here. This is a development source preview; no App Store release or update service is verified.").font(.subheadline).foregroundStyle(palette.ink)
                Link("View the public source", destination: URL(string: "https://github.com/GrapseeAgency/grapsee-phone")!).font(.subheadline).foregroundStyle(palette.blue)
            case "About your Phone account":
                Text("GrapMail is not connected to Phone. A My Card name or email is a local label, not a signed-in account. Saved numbers and calling preferences remain on this device.").font(.subheadline).foregroundStyle(palette.ink)
                Text("No cloud synchronization or account connection is available. Use local Phone tools without signing in.").font(.subheadline).foregroundStyle(palette.muted)
            case "Default Phone & Permissions":
                Text("Grapsee Phone is not a default cellular dialer on iPhone. Calls are reviewed and handed to system Phone. No call history, contacts or live cellular-call controls are accessed.").font(.subheadline).foregroundStyle(palette.ink)
                Text("Manage system calling options in iPhone Settings. No permissions or roles are changed by opening this page.").font(.subheadline).foregroundStyle(palette.muted)
            case "Privacy Policy", "Local-First Policy":
                Text("Local saved numbers, contact metadata and preferences remain in this app. It requires no account, does not read the iOS call log or OS contacts, and sends no analytics. A reviewed call or explicit Share action transfers only the chosen data to a system handler.").font(.subheadline).foregroundStyle(palette.ink)
                Link("Read project privacy and data documentation", destination: URL(string: "https://github.com/GrapseeAgency/grapsee-phone/blob/main/docs/privacy.md")!).font(.subheadline).foregroundStyle(palette.blue)
            case "Terms of Service":
                Text("A separate Terms of Service document is not published in this project's source preview. No account service agreement is presented here.").font(.subheadline).foregroundStyle(palette.ink)
            case "Open Source Licenses":
                Text("The public project repository does not declare a repository-wide license. Android Gradle wrapper build tooling includes separate license and notice files; that is not an iOS app license.").font(.subheadline).foregroundStyle(palette.ink)
                Link("View build-tool license notices", destination: URL(string: "https://github.com/GrapseeAgency/grapsee-phone/tree/main/third-party/gradle-wrapper")!).font(.subheadline).foregroundStyle(palette.blue)
            case "Regulatory & Compliance":
                Text("This development source preview does not claim telecom, carrier, or regulator certification. The system Phone app and carrier handle actual cellular service.").font(.subheadline).foregroundStyle(palette.ink)
            case "Support & Feedback":
                Text("The public project issues page is available. Do not post private numbers, contacts, notes, credentials or logs. Nothing is submitted automatically.").font(.subheadline).foregroundStyle(palette.ink)
                Link("Open public project issues", destination: URL(string: "https://github.com/GrapseeAgency/grapsee-phone/issues")!).font(.subheadline).foregroundStyle(palette.blue)
            case "Rate Grapsee Phone":
                Text("No verified App Store listing is available for this source preview. You may send feedback through the public project issues page.").font(.subheadline).foregroundStyle(palette.ink)
                Link("Project issues", destination: URL(string: "https://github.com/GrapseeAgency/grapsee-phone/issues")!).font(.subheadline).foregroundStyle(palette.blue)
            default:
                Text("Grapsee Phone is a local-first number preparation app. Your device handles actual calling and messaging.").font(.subheadline).foregroundStyle(palette.ink)
                Text("No account connection or system call log access.").font(.subheadline).foregroundStyle(palette.muted)
            }
        }
    }
    private var numberWarningSheet: some View {
        formPage(title: "Local call warning", subtitle: "Shown before review of outgoing calls in this app only.", close: { warningEditor = false }, primary: {
            guard let number = DialRules.normalized(warningNumber) else { notice = "Enter a valid phone number."; return }
            let label = String(warningLabel.trimmingCharacters(in: .whitespacesAndNewlines).prefix(120))
            guard !label.isEmpty else { notice = "Enter your reason for this warning."; return }
            guard localWarnings[number] != nil || localWarnings.count < 100 else { notice = "Your local warning list is full."; return }
            var all = localWarnings; all[number] = label
            writeCallingTools(warnings: all, mailbox: mailboxNumber)
            if localWarnings[number] == label { warningEditor = false }
        }) {
            editorField("Phone number", value: $warningNumber, keyboard: .phonePad)
            editorField("Your warning", value: $warningLabel)
        }
    }
    private var mailboxNumberSheet: some View {
        formPage(title: "Carrier access number", subtitle: "Use the standard dialable number supplied by your carrier. The app does not verify the carrier.", close: { mailboxEditor = false }, primary: {
            let value = mailboxDraft.trimmingCharacters(in: .whitespacesAndNewlines)
            if value.isEmpty {
                writeCallingTools(warnings: localWarnings, mailbox: "")
                if mailboxNumber.isEmpty { mailboxEditor = false }
            } else if let number = DialRules.normalized(value) {
                writeCallingTools(warnings: localWarnings, mailbox: number)
                if mailboxNumber == number { mailboxEditor = false }
            } else { notice = "Enter a standard phone number. Service codes are not supported." }
        }) {
            editorField("Carrier access number", value: $mailboxDraft, keyboard: .phonePad)
            Text("Saving this number does not dial it. Review is required before handing it to Phone. Clear the field to remove it.").font(.caption).foregroundStyle(palette.muted)
        }
    }
    private func formPage<Content: View>(
        title: String, subtitle: String, close: @escaping () -> Void, primary: (() -> Void)? = nil,
        saveEnabled: Bool = true, @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 4) {
                Button(action: close) { Image(systemName: "chevron.left").font(.system(size: 19, weight: .medium)).frame(width: 44, height: 44) }
                    .accessibilityLabel("Back")
                Text(title).font(.system(size: toolHeaderSize, weight: .semibold)).accessibilityAddTraits(.isHeader)
                Spacer(minLength: 4)
            }.buttonStyle(.plain).foregroundStyle(palette.ink).padding(.horizontal, 4)
            palette.border.frame(height: 0.65).accessibilityHidden(true)
            ScrollView {
                VStack(alignment: .leading, spacing: 13) {
                    if title == "My Card" {
                        HStack(alignment: .center, spacing: 10) {
                            Image(systemName: "person.crop.circle").font(.system(size: 28, weight: .regular))
                                .foregroundStyle(palette.blue).frame(width: 46, height: 46)
                                .background(palette.blue.opacity(0.10), in: RoundedRectangle(cornerRadius: 10))
                                .accessibilityHidden(true)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(myCard.name.isEmpty ? "Your local profile" : myCard.name).font(.system(size: toolBodySize + 2, weight: .semibold)).foregroundStyle(palette.ink)
                                Text("On this device · No account").font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                            }
                            Spacer(minLength: 0)
                        }.padding(10).frame(maxWidth: .infinity, alignment: .leading)
                            .background(palette.surface, in: RoundedRectangle(cornerRadius: 12))
                            .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: 0.65) }
                    }
                    Text(subtitle).font(.system(size: toolCaptionSize + 1)).foregroundStyle(palette.muted)
                    VStack(alignment: .leading, spacing: 8, content: content)
                        .padding(8).frame(maxWidth: .infinity, alignment: .leading)
                        .background(palette.surface, in: RoundedRectangle(cornerRadius: 12))
                        .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: 0.65) }
                }.padding(12).frame(maxWidth: 540).frame(maxWidth: .infinity)
            }.scrollDismissesKeyboard(.interactively)
            if let primary = primary {
                VStack(spacing: 9) {
                    Button(action: primary) {
                        Text("Save").font(.system(size: toolBodySize + 2, weight: .semibold)).foregroundStyle(.white)
                            .frame(maxWidth: .infinity, minHeight: 46)
                            .background(palette.buttonBlue, in: RoundedRectangle(cornerRadius: 10))
                    }.buttonStyle(.plain).disabled(!canSave || !saveEnabled)
                    Button("Cancel", action: close).font(.system(size: toolBodySize + 1, weight: .medium))
                        .foregroundStyle(palette.blue).frame(maxWidth: .infinity, minHeight: 44)
                }.padding(.horizontal, 12).padding(.vertical, 8).frame(maxWidth: 540).frame(maxWidth: .infinity)
                    .background(palette.background).overlay(alignment: .top) { palette.border.frame(height: 0.65) }
            }
        }.background(palette.background.ignoresSafeArea())
    }

    private func accountCaption(_ title: String) -> some View {
        Text(title).font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted)
            .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func accountRow(_ title: String, _ detail: String, icon: String, value: String = "", action: @escaping () -> Void) -> some View {
        Button { activateRouteRow(title, action: action) } label: {
            VStack(alignment: .leading, spacing: 3) {
                HStack(alignment: .top, spacing: 7) {
                    Image(systemName: icon).font(.system(size: 15, weight: .regular))
                        .foregroundStyle(palette.ink).frame(width: 16, height: 20).accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 3) {
                        if typeSize.isAccessibilitySize || value.isEmpty {
                            Text(title).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                            if !value.isEmpty { Text(value).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted) }
                        } else {
                            ViewThatFits(in: .horizontal) {
                                HStack(alignment: .firstTextBaseline, spacing: 7) {
                                    Text(title).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink).fixedSize()
                                    Spacer(minLength: 0)
                                    Text(value).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted).fixedSize()
                                }
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(title).font(.system(size: toolBodySize, weight: .medium)).foregroundStyle(palette.ink)
                                    Text(value).font(.system(size: toolCaptionSize)).foregroundStyle(palette.muted)
                                }
                            }
                        }
                        Text(detail).font(.system(size: toolCaptionSize - 0.5)).foregroundStyle(palette.muted).fixedSize(horizontal: false, vertical: true)
                    }.frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: "chevron.right").font(.system(size: 10, weight: .regular)).foregroundStyle(palette.muted.opacity(0.72))
                        .frame(width: 10, height: 20).accessibilityHidden(true)
                }
            }.padding(.horizontal, 10).padding(.vertical, 5).frame(minHeight: 44).contentShape(Rectangle())
        }.buttonStyle(PhoneSoftPressStyle()).id(title)
    }

    private var phoneMenuPage: some View {
        VStack(spacing: 0) {
            HStack(spacing: 4) {
                Button(action: popTool) { Image(systemName: "chevron.left").font(.system(size: 18, weight: .medium)).frame(width: 44, height: 44) }
                    .accessibilityLabel("Back")
                Text("Phone").font(.headline).accessibilityAddTraits(.isHeader)
                Spacer(minLength: 4)
            }.buttonStyle(PhoneSoftPressStyle()).foregroundStyle(palette.ink).padding(.horizontal, 4)
            palette.border.frame(height: 0.65).accessibilityHidden(true)
            ScrollViewReader { reader in
            ScrollView {
                VStack(alignment: .leading, spacing: 11) {
                    accountCaption("PHONE")
                    toolCard {
                        VStack(spacing: 0) {
                            accountRow("Recent Calls", "System call history availability", icon: "clock") { toolPath=[]; tab=4 }
                            rowDivider()
                            accountRow("Favorites & Speed Dial", "Local favorite contacts", icon: "star") { toolPath=[]; tab=3 }
                            rowDivider()
                            accountRow("Saved numbers", "Local saved contacts", icon: "person.2") { toolPath=[]; tab=1 }
                            rowDivider()
                            accountRow("Keypad", "Prepare a number for review", icon: "circle.grid.3x3.fill") { toolPath=[]; tab=0 }
                            rowDivider()
                            accountRow("Phone Search", "Find your saved numbers", icon: "magnifyingglass") { toolPath=[]; openPhoneSearch(from:2) }
                        }
                    }
                    accountCaption("CALLING & SAFETY")
                    toolCard {
                        VStack(spacing: 0) {
                            accountRow("Voicemail", "Carrier service availability", icon: "recordingtape", value: "Carrier") { openTool(.voicemail) }
                            rowDivider()
                            accountRow("Phone tools", "System calling and local tools", icon: "phone.circle") { openTool(.tools) }
                        }
                    }
                    accountCaption("SETTINGS")
                    toolCard {
                        VStack(spacing: 0) {
                            accountRow("Account & Settings", "Local guest profile and privacy", icon: "person.crop.circle") { openTool(.account) }
                            rowDivider()
                            accountRow("Phone Settings", "Calling and local preferences", icon: "gearshape", value: "Preferences") { openTool(.settings) }
                            rowDivider()
                            accountRow("Default Phone & Permissions", "System Phone handles calls", icon: "phone.circle") { settingsInfo="Default Phone & Permissions" }
                        }
                    }
                    Text("Grapsee Phone · " + appVersion).font(.caption2).foregroundStyle(palette.muted).frame(maxWidth:.infinity)
                }.padding(.horizontal,12).padding(.vertical,13).frame(maxWidth:540).frame(maxWidth:.infinity)
            }.scrollDismissesKeyboard(.interactively)
                .task { await restoreToolAnchor(.menu, reader: reader) }
            }
        }.background(palette.background.ignoresSafeArea())
    }

    private var accountPage: some View {
        VStack(spacing: 0) {
            HStack(spacing: 4) {
                Button(action: popTool) { Image(systemName: "chevron.left").font(.system(size: 18, weight: .medium)).frame(width: 44, height: 44) }
                    .accessibilityLabel("Back")
                Text("Account & Settings").font(.system(size: toolHeaderSize, weight: .semibold)).accessibilityAddTraits(.isHeader)
                Spacer(minLength: 4)
                Button { settingsInfo = "Support & Feedback" } label: {
                    Image(systemName: "questionmark.circle").frame(width: 44, height: 44)
                }.accessibilityLabel("Account help")
            }.buttonStyle(PhoneSoftPressStyle()).foregroundStyle(palette.ink).padding(.horizontal, 4)
            palette.border.frame(height: 0.65).accessibilityHidden(true)
            ScrollViewReader { reader in
            ScrollView {
                VStack(alignment: .leading, spacing: 11) {
                    toolCard {
                        VStack(alignment: .leading, spacing: 7) {
                            HStack(alignment: .top, spacing: 10) {
                                AccountPlaneGlyph()
                                    .stroke(palette.blue, style: StrokeStyle(lineWidth: 1.45, lineCap: .round, lineJoin: .round))
                                    .frame(width: 22, height: 23).frame(width: 34, height: 36)
                                    .background(palette.blue.opacity(0.12), in: RoundedRectangle(cornerRadius: 8))
                                    .accessibilityHidden(true)
                                VStack(alignment: .leading, spacing: 4) {
                                    Text("GrapMail account").font(.system(size: toolBodySize + 1, weight: .semibold)).foregroundStyle(palette.ink)
                                    Text("Guest · Local Phone").font(.system(size: toolCaptionSize, weight: .medium)).foregroundStyle(palette.muted)
                                    Text(myCard.name.isEmpty ? "No account connected. Saved numbers stay local." : myCard.name + " · Local My Card. No account connected.")
                                        .font(.caption).foregroundStyle(palette.muted)
                                }
                                Spacer(minLength: 0)
                            }
                            Button(action: beginMyCard) {
                                VStack(spacing: 2) {
                                    Label("Edit My Card", systemImage: "person.crop.circle").font(.system(size: toolBodySize + 1, weight: .semibold))
                                    Text("Manage your local profile").font(.system(size: toolCaptionSize)).opacity(0.9)
                                }.foregroundStyle(.white).padding(.vertical, 7)
                                    .frame(maxWidth: .infinity, minHeight: 44)
                                    .background(palette.buttonBlue, in: RoundedRectangle(cornerRadius: 10))
                            }.buttonStyle(.plain).disabled(!canSave)
                            Button { settingsInfo = "About your Phone account" } label: {
                                Text("Account connection unavailable").font(.caption.weight(.medium)).foregroundStyle(palette.muted)
                                    .frame(maxWidth: .infinity, minHeight: 40)
                            }.buttonStyle(.plain)
                        }.padding(10)
                    }
                    accountCaption("PHONE SETTINGS")
                    toolCard {
                        VStack(spacing: 0) {
                            accountRow("Phone General Settings", "Manage local app preferences", icon: "gearshape", value: "Preferences") { openTool(.settings) }
                            rowDivider()
                            accountRow("SIM & Calling Line", "System-managed cellular calling", icon: "simcard", value: "System Phone") { openTool(.sim) }
                            rowDivider()
                            accountRow("Sounds & Vibration", "Keypad haptics and system audio", icon: "bell", value: preferences.haptics.rawValue) { openTool(.sounds) }
                            rowDivider()
                            accountRow("Appearance & Accessibility", "System appearance and large keypad controls", icon: "figure.stand", value: scheme == .dark ? "Dark" : "Light") { openTool(.accessibility) }
                            rowDivider()
                            accountRow("Quick Responses", "Manage local response templates", icon: "message", value: "\(preferences.replies.count) saved") { openTool(.quickResponses) }
                            rowDivider()
                            accountRow("Blocked Numbers & Caller Safety", "Local warnings and system limitations", icon: "shield", value: "\(localWarnings.count) local") { openTool(.blockingSettings) }
                            rowDivider()
                            accountRow("Default Phone & Permissions", "iPhone Phone handles actual calls", icon: "phone.circle", value: "System") { settingsInfo = "Default Phone & Permissions" }
                            rowDivider()
                            accountRow("Voicemail & Calling Services", "Carrier managed availability", icon: "recordingtape", value: "Carrier") { openTool(.voicemail) }
                        }
                    }
                    accountCaption("CLOUD SYNC")
                    toolCard { unavailableRow("Account sync unavailable", description: "Phone has no account connection or cloud storage.", icon: "icloud.slash") }
                    accountCaption("DATA & PRIVACY")
                    toolCard {
                        VStack(spacing: 0) {
                            accountRow("Local-First Policy", "Local storage and explicit system handoff", icon: "lock", value: "On device") { settingsInfo = "Privacy Policy" }
                            rowDivider()
                            accountRow("Export & Manage Settings", "Non-personal export and local preference reset", icon: "square.and.arrow.up") { openTool(.advanced) }
                            rowDivider()
                            accountRow("About Grapsee Phone", appVersion, icon: "info.circle") { openTool(.about) }
                        }
                    }
                    Label("Local-First Privacy · Phone stores your saved numbers on this device. Cellular calls use system Phone.", systemImage: "checkmark.shield")
                        .font(.caption).foregroundStyle(palette.muted).padding(10).frame(maxWidth: .infinity, alignment: .leading)
                        .background(palette.inset, in: RoundedRectangle(cornerRadius: 9))
                    Text("Grapsee Phone · " + appVersion).font(.caption2).foregroundStyle(palette.muted).frame(maxWidth: .infinity)
                }.padding(.horizontal, 12).padding(.top, 13).padding(.bottom, 20)
                    .frame(maxWidth: 540).frame(maxWidth: .infinity)
            }.scrollDismissesKeyboard(.interactively)
                .task { await restoreToolAnchor(.account, reader: reader) }
            }
        }.background(palette.background.ignoresSafeArea())
    }

    private func tactileSheet<Content: View>(
        title: String, subtitle: String, close: @escaping () -> Void,
        dismissLabel: String = "Cancel", primaryLabel: String = "Save", primaryEnabled: Bool? = nil,
        primaryDanger: Bool = false, primary: (() -> Void)? = nil,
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
                    sheetFooter(close: close, dismissLabel: dismissLabel, primary: primary,
                                primaryLabel: primaryLabel, primaryEnabled: primaryEnabled ?? canSave, primaryDanger: primaryDanger)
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
        .accessibilityIdentifier("phoneContextSheet")
    }
    private func sheetFooter(close: @escaping () -> Void, dismissLabel: String, primary: (() -> Void)?,
                             primaryLabel: String, primaryEnabled: Bool, primaryDanger: Bool) -> some View {
        let dismiss = Button(dismissLabel, action: close).font(.body.weight(.medium))
            .frame(minHeight: 44).foregroundStyle(palette.muted)
        return Group {
            if let primary = primary {
                let action = Button(action: primary) {
                    Text(primaryLabel).font(.body.weight(.semibold)).foregroundStyle(.white)
                        .padding(.horizontal, 15).padding(.vertical, 4).frame(minHeight: 44)
                        .background(primaryDanger ? palette.danger : palette.buttonBlue, in: RoundedRectangle(cornerRadius: 12))
                }.disabled(!primaryEnabled)
                if typeSize.isAccessibilitySize {
                    VStack(spacing: 4) { action; dismiss }
                } else {
                    HStack { dismiss; Spacer(minLength: 8); action }
                }
            } else {
                dismiss.frame(maxWidth: .infinity)
            }
        }.buttonStyle(.plain)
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
        formPage(title: "Add Favorite Contact", subtitle: "Choose a locally saved number.", close: { addingFavorite = false }) {
            ForEach(lines.filter { !preferred.contains($0.number) }) { line in
                sheetOption(line.name, detail: line.number, icon: "person.crop.circle") {
                    if saveAssociations(favorites: preferred + [line.number]) { addingFavorite = false }
                }
            }
            sheetOption("Save a new number", detail: "Enter a number on the keypad first.", icon: "plus") {
                addingFavorite = false; tab = 0
            }
        }
    }
    private func assignmentSheet(_ key: String) -> some View {
        formPage(title: "Assign Speed Dial", subtitle: "Long-press \(key) to review the selected number.", close: { assigning = nil }) {
            if lines.isEmpty {
                Text("Save a number first.").font(.subheadline).foregroundStyle(palette.muted)
            }
            ForEach(lines) { line in
                sheetOption(line.name, detail: line.number, icon: assignments[key] == line.number ? "checkmark.circle.fill" : "person.crop.circle") {
                    if canSave {
                        var map = assignments; map[key] = line.number
                        if saveAssociations(speed: map) { assigning = nil }
                    }
                }
            }
            if assignments[key] != nil {
                sheetOption("Clear assignment", detail: "Leave this key unassigned.", icon: "xmark.circle") {
                    if canSave { var map = assignments; map.removeValue(forKey: key); if saveAssociations(speed: map) { assigning = nil } }
                }
            }
        }
    }
    private var noteSheet: some View {
        formPage(title: "Call note", subtitle: "Stored only on this device.", close: { editingNote = false }, primary: {
            if let line = selectedDetail, canSave {
                guard noteDraft.count <= 2000 else { notice = "Use at most 2,000 characters for a note."; return }
                var map = notes; map[line.number] = noteDraft
                if saveAssociations(storedNotes: map) { editingNote = false }
            }
        }) {
            TextEditor(text: $noteDraft).font(.body).foregroundStyle(palette.ink)
                .scrollContentBackground(.hidden).padding(8).frame(minHeight: 130)
                .background(palette.inset, in: RoundedRectangle(cornerRadius: 12))
                .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: 0.65) }
                .accessibilityLabel("Local call note")
        }
    }
    private var overline: some View { Text("GRAPSEE  /  PHONE").font(.caption.weight(.semibold)).tracking(2).foregroundStyle(tint) }
    @discardableResult private func persist(_ next:[SavedLine]) -> Bool {
        guard canSave else { notice = "Local storage is unavailable."; return false }
        do {
            let numbers = Set(next.map(\.number))
            try commitSnapshot(saved: next, contacts: encode(contactMeta.filter { numbers.contains($0.key) }),
                favorites: preferred.filter { numbers.contains($0) }, speed: assignments.filter { numbers.contains($0.value) },
                storedNotes: notes.filter { numbers.contains($0.key) })
            return true
        }
        catch { notice="Could not save the change. Try again."; return false }
    }
}

// Shared tactile Home surfaces. All colors derive from the same active appearance.
private struct HomePalette {
    let dark: Bool
    var accountPaper: Bool = false
    private func color(_ light: UInt32, _ night: UInt32) -> Color {
        let rgb = dark ? night : light
        return Color(red: Double((rgb >> 16) & 255) / 255,
                     green: Double((rgb >> 8) & 255) / 255,
                     blue: Double(rgb & 255) / 255)
    }
    var background: Color { color(accountPaper ? 0xFAF9F5 : 0xF5F3EE, 0x17191D) }
    var surface: Color { color(accountPaper ? 0xFEFDF9 : 0xFCFBF7, 0x1E222A) }
    var inset: Color { color(accountPaper ? 0xF3F1EB : 0xEDE9E0, 0x2A303A) }
    var border: Color { color(accountPaper ? 0xDDD8CE : 0xD9D5CB, 0x404854) }
    var ink: Color { color(0x151B28, 0xF3F5FA) }
    var muted: Color { color(0x605C52, 0xB9C2D0) }
    var blue: Color { color(accountPaper ? 0x2760ED : 0x2860D9, 0x77A7FF) }
    var buttonBlue: Color { color(accountPaper ? 0x2760ED : 0x2860D9, 0x285ABB) }
    var danger: Color { color(0xAC4141, 0xA33545) }
    var shadow: Color { .black.opacity(dark ? 0.25 : 0.055) }
}

/// Authored settings outline symbols matching the reference's fine-line family.
private struct PhoneSettingsSymbol: View {
    let name: String
    let color: Color
    private var authored: Bool {
        ["gearshape", "simcard", "phone.arrow.up.right", "recordingtape", "wifi", "shield", "nosign", "mic", "bell", "figure.stand", "message", "info.circle", "reorder", "quick", "pencil"].contains(name)
    }
    var body: some View {
        Group {
            if authored {
                PhoneSettingsOutline(name: name).stroke(color, style: StrokeStyle(lineWidth: 1.55, lineCap: .round, lineJoin: .round)).frame(width: 19, height: 19)
            } else {
                Image(systemName: name).font(.system(size: 17, weight: .regular)).foregroundStyle(color)
            }
        }.accessibilityHidden(true)
    }
}
private struct PhoneSettingsOutline: Shape {
    let name: String
    func path(in rect: CGRect) -> Path {
        func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
            CGPoint(x: rect.minX + x*rect.width/24, y: rect.minY + y*rect.height/24)
        }
        var p = Path()
        func line(_ x: CGFloat, _ y: CGFloat, _ xx: CGFloat, _ yy: CGFloat) {
            p.move(to: pt(x,y)); p.addLine(to: pt(xx,yy))
        }
        func ellipse(_ x: CGFloat, _ y: CGFloat, _ w: CGFloat, _ h: CGFloat) {
            p.addEllipse(in: CGRect(x: pt(x,y).x, y: pt(x,y).y, width: w*rect.width/24, height: h*rect.height/24))
        }
        switch name {
        case "gearshape":
            for i in 0..<32 {
                let theta = Double(i) * .pi/16
                let r = CGFloat([0,3].contains(i%4) ? 8 : 10)
                let q = pt(12 + r*CGFloat(cos(theta)), 12 + r*CGFloat(sin(theta)))
                if i == 0 { p.move(to:q) } else { p.addLine(to:q) }
            }
            p.closeSubpath(); ellipse(8.5,8.5,7,7)
        case "simcard":
            p.move(to:pt(6,2)); p.addLine(to:pt(15,2)); p.addLine(to:pt(20,7)); p.addLine(to:pt(20,22)); p.addLine(to:pt(6,22)); p.closeSubpath()
            for x in [CGFloat(10),14,17] { line(x,11,x,18) }; line(9,14,18,14)
        case "phone.arrow.up.right":
            p.move(to:pt(3,5)); p.addLine(to:pt(7,3)); p.addLine(to:pt(10,8)); p.addLine(to:pt(7,11)); p.addQuadCurve(to:pt(13,17),control:pt(9,15))
            p.addLine(to:pt(16,14)); p.addLine(to:pt(21,17)); p.addLine(to:pt(19,21)); p.addQuadCurve(to:pt(3,5),control:pt(8,23))
            line(13,8,21,1); line(16,1,21,1); line(21,1,21,6)
        case "recordingtape":
            ellipse(2,7,10,10); ellipse(12,7,10,10); line(7,17,17,17)
        case "wifi":
            for (x,y,w) in [(CGFloat(2),CGFloat(8),CGFloat(20)),(6,12,12),(10,16,4)] {
                p.move(to:pt(x,y)); p.addQuadCurve(to:pt(x+w,y),control:pt(12,y-7))
            }; ellipse(11.5,19,1,1)
        case "shield":
            p.move(to:pt(4,5)); p.addLine(to:pt(12,2)); p.addLine(to:pt(20,5)); p.addLine(to:pt(20,12))
            p.addQuadCurve(to:pt(12,22),control:pt(19,19)); p.addQuadCurve(to:pt(4,12),control:pt(5,19)); p.closeSubpath()
        case "nosign":
            ellipse(3,3,18,18); line(6,6,18,18)
        case "mic":
            p.move(to:pt(9,6)); p.addQuadCurve(to:pt(15,6),control:pt(12,-1)); p.addLine(to:pt(15,12))
            p.addQuadCurve(to:pt(9,12),control:pt(12,18)); p.closeSubpath()
            p.move(to:pt(5,10)); p.addQuadCurve(to:pt(19,10),control:pt(12,28))
            line(12,19,12,22); line(8,22,16,22)
        case "bell":
            p.move(to:pt(4,17)); p.addQuadCurve(to:pt(7,9),control:pt(7,15)); p.addQuadCurve(to:pt(17,9),control:pt(12,-2)); p.addQuadCurve(to:pt(20,17),control:pt(17,15)); p.closeSubpath()
            p.move(to:pt(9,20)); p.addQuadCurve(to:pt(15,20),control:pt(12,24))
        case "figure.stand":
            ellipse(10,2,4,4); line(4,9,20,9); line(12,7,12,15); line(12,15,8,22); line(12,15,16,22)
        case "message", "quick":
            p.move(to:pt(4,4)); p.addLine(to:pt(20,4)); p.addQuadCurve(to:pt(22,6),control:pt(22,4)); p.addLine(to:pt(22,16)); p.addQuadCurve(to:pt(20,18),control:pt(22,18))
            p.addLine(to:pt(10,18)); p.addLine(to:pt(5,22)); p.addLine(to:pt(5,18)); p.addLine(to:pt(2,18)); p.addLine(to:pt(2,6)); p.addQuadCurve(to:pt(4,4),control:pt(2,4)); p.closeSubpath()
            if name == "quick" { line(13,6,9,12); line(9,12,14,12); line(14,12,11,16) }
        case "info.circle":
            ellipse(3,3,18,18); ellipse(11.4,7,1.2,1.2); line(12,11,12,17); line(10,17,14,17)
        case "reorder":
            line(8,8,12,4); line(12,4,16,8); line(8,16,12,20); line(12,20,16,16)
        case "pencil":
            p.move(to:pt(4,20)); p.addLine(to:pt(6,14)); p.addLine(to:pt(17,3)); p.addLine(to:pt(21,7)); p.addLine(to:pt(10,18)); p.closeSubpath(); line(15,5,19,9)
        default: break
        }
        return p
    }
}

/// Calendar's authored paper-plane contour, shared across Phone platforms.
private struct AccountPlaneGlyph: Shape {
    func path(in rect: CGRect) -> Path {
        let u = min(rect.width, rect.height) / 24
        let x = rect.midX - 12*u, y = rect.midY - 12*u
        var path = Path()
        path.move(to: CGPoint(x: x+2*u, y: y+10.4*u))
        path.addLine(to: CGPoint(x: x+21.2*u, y: y+3.5*u))
        path.addLine(to: CGPoint(x: x+15.2*u, y: y+21.2*u))
        path.addLine(to: CGPoint(x: x+11.3*u, y: y+13.7*u))
        path.closeSubpath()
        path.move(to: CGPoint(x: x+11.3*u, y: y+13.7*u))
        path.addLine(to: CGPoint(x: x+20.6*u, y: y+4.2*u))
        return path
    }
}

private struct PhoneSoftPressStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .opacity(configuration.isPressed ? 0.78 : 1)
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.987 : 1)
            .animation(reduceMotion ? nil : .easeOut(duration: configuration.isPressed ? 0.09 : 0.16), value: configuration.isPressed)
    }
}

private struct PhoneReferenceHome: View {
    let lines: [SavedLine]
    let favorites: [SavedLine]
    let palette: HomePalette
    @Binding var filter: String
    @Binding var expanded: Bool
    let openKeypad: () -> Void
    let openSaved: () -> Void
    let openFavorites: () -> Void
    let openRecent: () -> Void
    let openTools: () -> Void
    let openMenu: () -> Void
    let openMailbox: () -> Void
    let openSettings: () -> Void
    let openProfile: () -> Void
    let openSearch: () -> Void
    let openDetail: (SavedLine) -> Void
    let useNumber: (String) -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var search = ""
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
            }.buttonStyle(PhoneSoftPressStyle()).accessibilityLabel("Open keypad")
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
                        Text("Voice search is not available in this version. Enter a name or number in the search field.")
                            .font(.body).foregroundStyle(palette.muted)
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
    private var searchBar: some View {
        HStack(spacing: 4) {
            Button { searching = false; openMenu() } label: {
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
            Button { searching = false; openProfile() } label: {
                Image(systemName: "person.crop.circle.fill").font(.system(size: 27))
                    .foregroundStyle(palette.muted).frame(minWidth: 44, minHeight: 44)
            }.accessibilityLabel("Profile")
        }.buttonStyle(PhoneSoftPressStyle()).foregroundStyle(palette.muted).padding(.horizontal, 12)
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
                        if item == "Voicemail" { openMailbox() }
                        else if item != "Contacts" && item != "All" { openRecent() }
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
                        .accessibilityIdentifier("phoneHomeFilter_" + item)
                        .accessibilityAddTraits(filter == item ? [.isSelected] : [])
                }
            }.padding(.horizontal, 15)
        }
    }
    private var favoritesCard: some View {
        VStack(alignment: .leading, spacing: 3) {
            HStack {
                Button { withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.18)) { expanded.toggle() } } label: {
                    HStack(spacing: 6) {
                        Text("Favorites").font(.subheadline.weight(.medium))
                        Image(systemName: expanded ? "chevron.down" : "chevron.right").font(.caption)
                    }.frame(minHeight: 44)
                }.accessibilityValue(expanded ? "Expanded" : "Collapsed")
                    .accessibilityIdentifier("phoneHomeFavoritesToggle")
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
