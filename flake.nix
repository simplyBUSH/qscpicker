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
            "3.22.1"
            "3.31.6"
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
            (pkgs.mkShell.override { stdenv = pkgs.clangStdenv; }) {
              name = if enableEmulator then "qscpicker-android-cpp-emulator" else "qscpicker-android-cpp";

              packages =
                with pkgs;
                [
                  androidSdk

                  gradle
                  jdk
                  kotlin
                  kotlin-language-server

                  ccache
                  clang-tools # clangd, clang-format, clang-tidy
                  cmake
                  lldb
                  ninja
                  pkg-config

                  glslang
                  shaderc
                  vulkan-headers

                  catch2_3
                  glm
                  gtest
                  libyuv
                  opencv
                  stb

                  scrcpy
                ]
                ++ lib.optionals pkgs.stdenv.hostPlatform.isLinux [
                  gdb
                  binutils
                ];

              ANDROID_HOME = androidHome;
              ANDROID_SDK_ROOT = androidHome;
              ANDROID_NDK_ROOT = androidNdkRoot;
              ANDROID_NDK_HOME = androidNdkRoot;
              CMAKE_TOOLCHAIN_FILE = "${androidNdkRoot}/build/cmake/android.toolchain.cmake";
              JAVA_HOME = "${jdk}";

              GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${aapt2Bin}";

              shellHook = ''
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
