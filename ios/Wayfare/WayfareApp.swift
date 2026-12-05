import SwiftUI
import UIKit
import WayfareCore

@main
struct WayfareApp: App {
  @State private var store = AppStore()
  @Environment(\.scenePhase) private var scenePhase

  init() {
    // Manrope in the navigation bar too. Only the title fonts are set: any
    // background configuration would replace the bar's Liquid Glass.
    let bar = UINavigationBar.appearance()
    if let large = UIFont(name: Cereal.bold, size: 34) {
      bar.largeTitleTextAttributes = [.font: UIFontMetrics(forTextStyle: .largeTitle).scaledFont(for: large)]
    }
    if let inline = UIFont(name: Cereal.semibold, size: 17) {
      bar.titleTextAttributes = [.font: UIFontMetrics(forTextStyle: .headline).scaledFont(for: inline)]
    }
  }

  var body: some Scene {
    WindowGroup {
      Group {
        if store.userId == nil || store.recovery {
          AuthScreen()
        } else {
          TripsScreen().id(store.userId)
        }
      }
      .environment(store)
      // Compose sets bodyLarge as the default text style; anything that does not
      // name its own style should inherit Manrope rather than fall back to SF.
      .typeStyle(.bodyLarge)
      .tint(Palette.glassTint)
      .task { await store.start() }
      .task(id: scenePhase) {
        guard scenePhase == .active else { return }
        await store.refreshFX()
        await store.refresh()
        // Foreground retry is also the iOS offline queue's retry opportunity.
        var ticks = 0
        while !Task.isCancelled {
          do { try await Task.sleep(for: .seconds(30)) } catch { return }
          ticks += 1
          if ticks.isMultiple(of: 10) { await store.refresh() }
          else { await store.refreshPending() }
        }
      }
      .onOpenURL { url in
        if url.scheme == "wayfare-ios", url.host == "join" {
          store.pendingInvite = url.lastPathComponent.uppercased()
        } else {
          Task { await store.handleURL(url) }
        }
      }
    }
  }
}
