import SwiftUI
import UIKit

private let loginBackgroundImage: UIImage = {
  guard let path = Bundle.main.path(forResource: "login-background", ofType: "png"),
    let image = UIImage(contentsOfFile: path)
  else {
    assertionFailure("Missing login-background.png from the app bundle")
    return UIImage()
  }
  return image
}()

struct AuthScreen: View {
  @Environment(AppStore.self) private var store
  @State private var signup = false
  @State private var name = ""
  @State private var email = ""
  @State private var password = ""
  @State private var busy = false
  @State private var error: String?
  @State private var fieldErrors: [String: String] = [:]

  var body: some View {
    NavigationStack {
      ZStack {
        // The photograph is the content; the form is the control floating on it.
        GeometryReader { geometry in
          Image(uiImage: loginBackgroundImage)
            .resizable()
            .scaledToFill()
            .frame(width: geometry.size.width, height: geometry.size.height)
            .clipped()
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
        GeometryReader { geometry in
          ScrollView {
            VStack(alignment: .leading, spacing: 0) {
              Spacer(minLength: 120)
              panel
            }
            .padding(.horizontal, 16).padding(.bottom, 12)
            .frame(maxWidth: 480)
            .frame(maxWidth: .infinity, minHeight: geometry.size.height, alignment: .bottom)
          }
          .scrollContentBackground(.hidden)
          .scrollDismissesKeyboard(.interactively)
          .foregroundStyle(Palette.ink)
        }
      }
    }
  }

  /// The whole form on one pane of glass over the photograph.
  private var panel: some View {
    VStack(alignment: .leading, spacing: 20) {
      HStack(spacing: 8) {
        Image(systemName: "airplane.departure").font(.system(size: 18, weight: .semibold))
        Text("wayfare").typeStyle(.titleLarge)
      }.foregroundStyle(Palette.accentInk)
      VStack(alignment: .leading, spacing: 8) {
        Text(store.recovery ? "A fresh start." : "Go places.\nKeep count.")
          .typeStyle(.displaySmall).fixedSize(horizontal: false, vertical: true)
        Text(
          store.recovery
            ? "Choose a new password for your account."
            : "A little ledger for your next big chapter."
        ).typeStyle(.bodyMedium).foregroundStyle(Palette.charcoal)
      }
      .frame(maxWidth: .infinity, alignment: .leading)
      if !store.configured {
        Notice(
          text:
            "Add your public Supabase configuration to ios/Config/Local.xcconfig, then rebuild the app."
        )
      }
      if let error { Notice(text: error, isError: true) }
      if let notice = store.notice { Notice(text: notice) }
      if !store.recovery {
        Picker("Account", selection: $signup) {
          Text("Sign in").tag(false)
          Text("Create account").tag(true)
        }
        .pickerStyle(.segmented)
        .onChange(of: signup) {
          fieldErrors = [:]
          error = nil
          store.notice = nil
        }
      }
      VStack(alignment: .leading, spacing: 16) {
        if signup && !store.recovery { field("Your name", text: $name, content: .name) }
        if !store.recovery { field("Email address", text: $email, content: .emailAddress) }
        LabeledField(label: "Password", error: fieldErrors["password"]) {
          SecureField("At least 6 characters", text: $password)
            .textContentType(signup || store.recovery ? .newPassword : .password)
            .typeStyle(.bodyLarge).accessibilityLabel("Password")
        }
      }
      VStack(spacing: 12) {
        PrimaryButton(
          title: store.recovery ? "Update password" : signup ? "Create account" : "Sign in",
          busy: busy, action: submit
        ).disabled(!store.configured)
        if !store.recovery {
          SecondaryButton(title: "Continue with Google", icon: "person.badge.key") {
            run { try await store.signInWithGoogle() }
          }
        }
      }
      if !store.recovery {
        ViewThatFits(in: .horizontal) {
          HStack(spacing: 16) { helpLinks }
          VStack(alignment: .leading, spacing: 4) { helpLinks }
        }
        .frame(maxWidth: .infinity)
      } else {
        Button("Back to sign in") { run { try await store.signOut() } }
          .typeStyle(.labelMedium).foregroundStyle(Palette.ink)
          .frame(maxWidth: .infinity, minHeight: 44)
      }
    }
    .disabled(busy || !store.configured)
    .padding(24)
    .glassEffect(.regular, in: .rect(cornerRadius: Radius.panel, style: .continuous))
    .animation(.smooth(duration: 0.25), value: signup)
  }

  @ViewBuilder private var helpLinks: some View {
    Button("Forgot your password?") {
      run {
        guard validateEmail() else { return }
        try await store.resetPassword(email: email)
      }
    }.typeStyle(.bodyMedium).foregroundStyle(Palette.charcoal).frame(minHeight: 44)
    Button("Resend confirmation email") {
      run {
        guard validateEmail() else { return }
        try await store.resendConfirmation(email: email)
      }
    }.typeStyle(.bodyMedium).foregroundStyle(Palette.charcoal).frame(minHeight: 44)
  }

  private func submit() {
    fieldErrors = [:]
    if !store.recovery && !email.contains("@") {
      fieldErrors["email"] = "Enter a valid email address."
      return
    }
    if signup && !store.recovery && name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
      fieldErrors["name"] = "Enter the name your travel companions will see."
      return
    }
    guard password.count >= 6 else {
      fieldErrors["password"] = "Use at least six characters for your password."
      return
    }
    run {
      if store.recovery {
        try await store.updatePassword(password)
      } else if signup {
        try await store.signUp(name: name, email: email, password: password)
      } else {
        try await store.signIn(email: email, password: password)
      }
    }
  }

  private func field(_ label: String, text: Binding<String>, content: UITextContentType)
    -> some View
  {
    WayfareTextField(label: label, text: text, error: fieldErrors[content == .name ? "name" : "email"])
      .textContentType(content)
      .textInputAutocapitalization(content == .name ? .words : .never)
      .keyboardType(content == .emailAddress ? .emailAddress : .default).autocorrectionDisabled()
  }

  private func validateEmail() -> Bool {
    guard email.contains("@") else {
      fieldErrors["email"] = "Enter your email address first."
      return false
    }
    return true
  }

  private func run(_ action: @escaping () async throws -> Void) {
    guard !busy else { return }
    busy = true
    error = nil
    store.notice = nil
    Task {
      defer { busy = false }
      do { try await action() } catch { self.error = error.localizedDescription }
    }
  }
}
