import SwiftUI
import UIKit

struct PhoneHome: View {
    @State private var tab = 0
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
    private let tint = Color("PhoneAccent")
    private let rows = [["1","2","3"],["4","5","6"],["7","8","9"],["+","0","⌫"]]
    private let legends = ["2":"ABC","3":"DEF","4":"GHI","5":"JKL","6":"MNO","7":"PQRS","8":"TUV","9":"WXYZ","+":"PREFIX","⌫":"DELETE"]
    private var draft: DialRules.Draft { DialRules.inspect(number) }
    private var normalized: String? { draft.number }

    var body: some View {
        TabView(selection: $tab) {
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
                            if let n=normalized { chosen=n; draftFeedback=nil; confirmDial=true }
                        } label: {
                            Label("Continue to phone",systemImage:"phone.fill").frame(maxWidth:.infinity,minHeight:42)
                        }.buttonStyle(.borderedProminent).disabled(normalized == nil)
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
            }.tag(0).tabItem { Label("Keypad",systemImage:"circle.grid.3x3.fill") }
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
            }.tag(1).tabItem { Label("Saved",systemImage:"star") }
        }.tint(tint)
        .onChange(of: tab) { _ in draftFeedback = nil }
        .task {
            #if DEBUG && targetEnvironment(simulator)
            if PhoneHandoffFixture.isEnabled { lines = []; canSave = false; return }
            #endif
            do { lines=try LineStore.read(); canSave=true } catch { canSave=false; notice="Saved numbers could not be loaded. The stored list has not been changed." } }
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
