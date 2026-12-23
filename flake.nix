{
  description = "Entwicklungsumgebung für Stashbook";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-26.11";

  outputs = { nixpkgs, ... }:
    let
      system = "x86_64-linux";
      pkgs = nixpkgs.legacyPackages.${system};
      # Native Bibliotheken, die Minecraft zur Laufzeit lädt
      libs = with pkgs; [
        libGL
        vulkan-loader
        wayland
        libxkbcommon
        libx11
        libxcursor
        libxext
        libxi
        libxinerama
        libxrandr
        libxxf86vm
        libxcb
        openal
        libpulseaudio
        udev
        stdenv.cc.cc.lib
      ];
    in
    {
      devShells.${system}.default = pkgs.mkShell {
        # xvfb-run: Client-Tests ohne sichtbares Fenster
        packages = [ pkgs.jdk25 pkgs.xvfb-run ];
        JAVA_HOME = pkgs.jdk25.home;
        LD_LIBRARY_PATH = pkgs.lib.makeLibraryPath libs;
        # Softwaretreiber für Umgebungen ohne Grafikkarte, nur auf Wunsch genutzt
        STASHBOOK_MESA = "${pkgs.mesa}";
      };
    };
}
