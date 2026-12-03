import AVFoundation
import AVKit
import SwiftUI
import UniformTypeIdentifiers

@main
@MainActor
struct LogosBoxApp: App {
    @StateObject private var playback = Playback()

    var body: some Scene {
        WindowGroup { MainTabs(playback: playback) }
    }
}

@MainActor
final class Playback: ObservableObject {
    let player = AVPlayer()
    @Published private(set) var title: String?
    @Published var expanded = false

    func play(_ url: URL, title: String) {
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        try? AVAudioSession.sharedInstance().setActive(true)
        if (player.currentItem?.asset as? AVURLAsset)?.url != url {
            player.replaceCurrentItem(with: AVPlayerItem(url: url))
        }
        self.title = title
        player.play()
    }

    func stop() {
        player.pause()
        player.replaceCurrentItem(with: nil)
        title = nil
        expanded = false
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}

private struct MainTabs: View {
    @ObservedObject var playback: Playback

    var body: some View {
        TabView {
            NavigationStack { SearchHome(playback: playback) }
                .tabItem { Label("홈", systemImage: "house") }
            NavigationStack { LiveScreen(playback: playback) }
                .tabItem { Label("라이브", systemImage: "dot.radiowaves.left.and.right") }
            NavigationStack { LibraryScreen(playback: playback) }
                .tabItem { Label("보관함", systemImage: "archivebox") }
            NavigationStack {
                List {
                    Link("교회 홈페이지", destination: URL(string: "https://www.yonsei.or.kr/")!)
                    Link("YBSTV", destination: URL(string: "https://www.ybstv.com/")!)
                }
                .navigationTitle("더보기")
            }
            .tabItem { Label("더보기", systemImage: "ellipsis.circle") }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if let title = playback.title, !playback.expanded {
                HStack(spacing: 12) {
                    VideoPlayer(player: playback.player)
                        .frame(width: 96, height: 54)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                    Button {
                        playback.expanded = true
                    } label: {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(title).lineLimit(2)
                            Text("재생 화면 열기").font(.caption).foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                    }
                    .buttonStyle(.plain)
                    Button { playback.stop() } label: {
                        Image(systemName: "xmark").frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("재생 종료")
                }
                .padding(.horizontal, 16).padding(.vertical, 6)
                .background(.regularMaterial)
            }
        }
        .sheet(isPresented: $playback.expanded) {
            NavigationStack {
                VideoPlayer(player: playback.player)
                    .navigationTitle(playback.title ?? "재생")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .topBarTrailing) {
                            Button("작게 보기") { playback.expanded = false }
                        }
                    }
            }
        }
    }
}

private struct SearchHome: View {
    @ObservedObject var playback: Playback
    @State private var query = ""
    @State private var submitted = ""
    @State private var results: [ChurchFeed.Video] = []
    @State private var history = UserDefaults.standard.stringArray(forKey: "recentSearches") ?? []
    @State private var loading = true
    @State private var failed = false
    @FocusState private var searchFocused: Bool

    var body: some View {
        List {
            HStack {
                Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
                TextField("설교 제목 검색", text: $query)
                    .focused($searchFocused)
                    .submitLabel(.search)
                    .onSubmit { search(query) }
                Button("검색") { search(query) }.buttonStyle(.borderless)
            }
            if submitted.isEmpty, !history.isEmpty {
                Section("최근 검색") {
                    ForEach(history, id: \.self) { term in
                        Button(term) { search(term) }
                    }
                    .onDelete { indices in
                        history.remove(atOffsets: indices)
                        saveHistory()
                    }
                    Button("검색 기록 전체 삭제") {
                        history = []
                        saveHistory()
                    }
                }
            }
            Section(submitted.isEmpty ? "최근 예배" : "검색 결과") {
                if loading {
                    ProgressView("영상을 불러오는 중")
                } else if failed {
                    Button("다시 불러오기") { Task { await load() } }
                } else if results.isEmpty {
                    Text("검색 결과가 없어요").foregroundStyle(.secondary)
                } else {
                    ForEach(results) { video in
                        Button {
                            playback.play(video.url, title: video.title)
                        } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(video.title).foregroundStyle(.primary)
                                    Text(video.date).font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "play.circle").accessibilityHidden(true)
                            }
                        }
                    }
                }
            }
        }
        .navigationTitle("로고스박스")
        .task(id: submitted) { await load() }
        .refreshable { await load() }
    }

    private func search(_ input: String) {
        let term = String(input.trimmingCharacters(in: .whitespacesAndNewlines).prefix(100))
        query = term
        searchFocused = false
        if !term.isEmpty {
            history.removeAll { ChurchFeed.fold($0) == ChurchFeed.fold(term) }
            history.insert(term, at: 0)
            history = Array(history.prefix(12))
            saveHistory()
        }
        submitted = term
    }

    private func saveHistory() {
        UserDefaults.standard.set(history, forKey: "recentSearches")
    }

    private func load() async {
        let term = submitted
        loading = true
        failed = false
        do {
            let videos = try await ChurchFeed.videos(matching: term)
            guard !Task.isCancelled, term == submitted else { return }
            results = videos
        } catch {
            guard !Task.isCancelled, term == submitted else { return }
            failed = true
        }
        loading = false
    }
}

private struct LiveScreen: View {
    @ObservedObject var playback: Playback
    @State private var stream: URL?
    @State private var loading = true
    @State private var failed = false

    var body: some View {
        List {
            if loading {
                ProgressView("방송 상태 확인 중")
            } else if failed {
                Button("방송 상태 다시 확인") { Task { await load() } }
            } else if let stream {
                Button { playback.play(stream, title: "라이브 예배") } label: {
                    Label("라이브 시청", systemImage: "play.circle")
                }
            } else {
                Text("지금은 방송 중이 아니에요")
            }
        }
        .navigationTitle("라이브")
        .task { await load() }
        .refreshable { await load() }
    }

    private func load() async {
        loading = true
        do {
            stream = try await ChurchFeed.liveStream()
            failed = false
        } catch {
            if Task.isCancelled { return }
            failed = true
        }
        loading = false
    }
}

private struct LibraryScreen: View {
    @ObservedObject var playback: Playback
    @State private var files: [URL] = []
    @State private var picking = false
    @State private var failed = false
    private let library = URL.documentsDirectory.appending(path: "LogosBox", directoryHint: .isDirectory)

    var body: some View {
        List {
            if files.isEmpty {
                Text("파일 앱에서 영상이나 음성을 가져올 수 있어요").foregroundStyle(.secondary)
            }
            ForEach(files, id: \.self) { file in
                Button {
                    playback.play(file, title: file.lastPathComponent)
                } label: {
                    Label(file.lastPathComponent, systemImage: "play.circle")
                }
            }
        }
        .navigationTitle("보관함")
        .toolbar {
            Button { picking = true } label: { Label("파일 가져오기", systemImage: "plus") }
        }
        .fileImporter(isPresented: $picking, allowedContentTypes: [.movie, .audio]) { result in
            do {
                let file = try result.get()
                let scoped = file.startAccessingSecurityScopedResource()
                defer { if scoped { file.stopAccessingSecurityScopedResource() } }
                try FileManager.default.createDirectory(at: library, withIntermediateDirectories: true)
                let target = library.appending(path: file.lastPathComponent, directoryHint: .notDirectory)
                try FileManager.default.copyItem(at: file, to: target)
                load()
            } catch {
                failed = true
            }
        }
        .alert("파일을 가져오지 못했어요", isPresented: $failed) {
            Button("확인", role: .cancel) {}
        } message: {
            Text("파일을 열 수 있는지, 같은 이름의 파일이 보관함에 있는지 확인해 주세요.")
        }
        .onAppear(perform: load)
    }

    private func load() {
        files = ((try? FileManager.default.contentsOfDirectory(
            at: library, includingPropertiesForKeys: nil, options: .skipsHiddenFiles
        )) ?? []).sorted { $0.lastPathComponent.localizedStandardCompare($1.lastPathComponent) == .orderedAscending }
    }
}
