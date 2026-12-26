{
  description = "Android C++ (NDK/JNI) dev environment for overlay & screen analysis app";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixpkgs-unstable";
  };

  outputs =
    { self, nixpkgs }:
    let
      supportedSystems = [
        "x86_64-linux"
        "aarch64-darwin"
      ];

      forAllSystems =
        f:
        nixpkgs.lib.genAttrs supportedSystems (
          system:
          f (
            import nixpkgs {
              inherit system;
              config = {
                allowUnfree = true;
                android_sdk.accept_license = true;
              };
            }
          )
        );
    in
    {
      devShells = forAllSystems (
        pkgs:
        let
          lib = pkgs.lib;

          # Pinned SDK/NDK versions matching modern AGP and Android 15/16
          # (MediaProjection screen capture + SYSTEM_ALERT_WINDOW overlay APIs)
          primaryBuildToolsVersion = "36.0.0";
          buildToolsVersions = [
            "35.0.1"
            primaryBuildToolsVersion
          ];
          platformVersions = [
            "35"
            "36"
          ];
          ndkVersion = "29.0.14206865"; # NDK r29 LTS
          cmakeVersions = [
            "3.22.1" # AGP default
            "3.31.6" # Modern CMake 3.x without CMake 4 breaking older CMakeLists.txt
          ];

          jdk = pkgs.jdk21;

          ndkHostTag =
            if pkgs.stdenv.hostPlatform.isDarwin then
              "darwin-x86_64"
            else
              "linux-x86_64";

          emulatorAbi =
            if pkgs.stdenv.hostPlatform.isAarch64 then
              "arm64-v8a"
            else
              "x86_64";

          mkAndroidShell =
            {
              enableEmulator ? false,
            }:
            let
              androidComposition = pkgs.androidenv.composeAndroidPackages {
                cmdLineToolsVersion = "latest";
                platformToolsVersion = "latest";
                inherit
                  buildToolsVersions
                  platformVersions
                  cmakeVersions
                  ;
                includeNDK = true;
                ndkVersions = [ ndkVersion ];
                includeCmake = pkgs.stdenv.hostPlatform.isx86_64 || pkgs.stdenv.hostPlatform.isDarwin;

                # Emulator & system images (only enabled in devShells.emulator)
                includeEmulator = enableEmulator;
                includeSystemImages = enableEmulator;
                systemImageTypes = [ "google_apis" ];
                abiVersions = [ emulatorAbi ];

                includeSources = false;
                useGoogleAPIs = false;
                useGoogleTVAddOns = false;
              };

              androidSdk = androidComposition.androidsdk;
              androidHome = "${androidSdk}/libexec/android-sdk";
              androidNdkRoot = "${androidHome}/ndk/${ndkVersion}";
              aapt2Bin = "${androidHome}/build-tools/${primaryBuildToolsVersion}/aapt2";
            in
            # Use clangStdenv so host C++ builds/tests match Android NDK's Clang toolchain
            (pkgs.mkShell.override { stdenv = pkgs.clangStdenv; }) {
              name = if enableEmulator then "cpicker-android-cpp-emulator" else "cpicker-android-cpp";

              packages =
                with pkgs;
                [
                  # Android SDK, NDK, platform-tools (adb), build-tools, cmdline-tools
                  androidSdk

                  # JVM / Gradle / Kotlin shell (needed for MediaProjection & overlay WindowManager Service + JNI bridge)
                  jdk
                  gradle
                  kotlin
                  kotlin-language-server

                  # C++ build, LSP, formatting, linting, and debugging tools
                  clang-tools # clangd, clang-format, clang-tidy
                  cmake
                  ninja
                  pkg-config
                  ccache
                  lldb

                  # GPU / shader tooling (for OpenGL ES / Vulkan overlay rendering or GPU screen analysis)
                  shaderc # glslc
                  glslang
                  vulkan-headers

                  # Host C++ libraries for prototyping & unit-testing screen/color analysis algorithms on desktop
                  # NOTE: For the Android APK .so targets, cross-compile third-party C++ deps using
                  # $CMAKE_TOOLCHAIN_FILE (or CMake FetchContent / Gradle Prefab AARs). Android NDK already
                  # bundles libandroid, libjnigraphics, libmediandk (AHardwareBuffer), libGLESv3, libEGL,
                  # libvulkan, and liblog.
                  opencv
                  libyuv
                  glm
                  stb
                  gtest
                  catch2_3

                  # Physical device mirroring & debugging (great for testing overlays & screen capture)
                  scrcpy
                ]
                ++ lib.optionals pkgs.stdenv.hostPlatform.isLinux [
                  gdb
                  binutils # readelf, nm, objdump for inspecting .so JNI symbols
                ];

              ANDROID_HOME = androidHome;
              ANDROID_SDK_ROOT = androidHome;
              ANDROID_NDK_ROOT = androidNdkRoot;
              ANDROID_NDK_HOME = androidNdkRoot;
              CMAKE_TOOLCHAIN_FILE = "${androidNdkRoot}/build/cmake/android.toolchain.cmake";
              JAVA_HOME = "${jdk}";

              # Critical on NixOS: override Maven-downloaded dynamically-linked aapt2 with Nix-patched aapt2
              GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${aapt2Bin}";

              shellHook = ''
                # Append NDK llvm bin after host PATH so host `clang`/`clang++` stays wrapped by Nix
                # while target-prefixed compilers (e.g. aarch64-linux-android35-clang++) remain on PATH.
                export PATH="$PATH:${androidHome}/build-tools/${primaryBuildToolsVersion}:${androidNdkRoot}/toolchains/llvm/prebuilt/${ndkHostTag}/bin"

                echo "Android C++ (NDK) dev shell ready:"
                echo "  ANDROID_HOME         = $ANDROID_HOME"
                echo "  ANDROID_NDK_ROOT     = $ANDROID_NDK_ROOT"
                echo "  CMAKE_TOOLCHAIN_FILE = $CMAKE_TOOLCHAIN_FILE"
                echo "  JAVA_HOME            = $JAVA_HOME"
                echo "  Gradle aapt2 override= ${aapt2Bin}"
              '';
            };
        in
        {
          default = mkAndroidShell { enableEmulator = false; };
          emulator = mkAndroidShell { enableEmulator = true; };
        }
      );
    };
}
