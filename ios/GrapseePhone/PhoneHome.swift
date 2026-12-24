import SwiftUI
import UIKit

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
                history(detail)
            } else if tab == 3 {
                favoritesPage
            } else if tab == 2 {
                PhoneReferenceHome(lines: lines, favorites: favorites, palette: palette,
                    openKeypad: { tab = 0 },
                    openSaved: { tab = 1 },
                    openFavorites: { tab = 3 },
                    openDetail: { selectedDetail = $0 },
                    useNumber: { n in number = n; draftFeedback = nil; tab = 0 })
            } else if tab == 0 {
                keypadPage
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
                            Button(line.name) { selectedDetail = line }.font(.headline)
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
            if !editingNumber && selectedDetail == nil {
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
            do { lines=try LineStore.read(); canSave=true } catch { canSave=false; notice="Saved numbers could not be loaded. The stored list has not been changed." } }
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
        .accessibilityHidden(addingFavorite || assigning != nil || editingNote)
        .overlay {
            if addingFavorite { selectionSheet }
            else if let key = assigning { assignmentSheet(key) }
            else if editingNote { noteSheet }
        }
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
            .foregroundStyle((tab == index || (tab == 3 && index == 2)) ? palette.blue : palette.muted)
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
                pageHeader("Call History", back: { selectedDetail = nil })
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
                            Button { selectedDetail = line } label: {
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
            if let selected = selectedDetail { selectedDetail = next.first(where: { $0.number == selected.number }) }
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
            TextField("Search saved numbers...", text: $search)
                .font(.body).foregroundStyle(palette.ink)
                .onChange(of: search) { text in if !text.isEmpty { filter = "Contacts" } }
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
            .overlay { Capsule().strokeBorder(palette.border, lineWidth: 0.65) }
            .shadow(color: palette.shadow, radius: 3, x: 0, y: 2)
            .padding(.horizontal, 15)
    }
    private var filters: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(categories, id: \.self) { item in
                    Button {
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
                Button("Open keypad", action: openKeypad)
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
