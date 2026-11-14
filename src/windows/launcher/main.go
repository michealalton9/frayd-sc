package main

import (
	"archive/zip"
	"crypto/sha256"
	_ "embed"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"syscall"
	"unsafe"
)

//go:embed frayd.jar
var jar []byte

const (
	title          = "Frayd Injector"
	javaMajor      = 21
	jdkFolder      = "jdk-21"
	assetsURL      = "https://api.adoptium.net/v3/assets/latest/21/hotspot?os=windows&architecture=x64&image_type=jdk&vendor=eclipse"
	mbYesNo        = 0x04
	mbIconError    = 0x10
	mbIconQuestion = 0x20
	idYes          = 6
)

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")
)

type asset struct {
	Binary struct {
		Package struct {
			Link     string `json:"link"`
			Checksum string `json:"checksum"`
			Size     int64  `json:"size"`
		} `json:"package"`
	} `json:"binary"`
}

func main() {
	if err := run(); err != nil {
		messageBox(err.Error(), mbIconError)
		os.Exit(1)
	}
}

func run() error {
	base, err := dataDir()
	if err != nil {
		return err
	}
	jarPath, err := writeJar(base)
	if err != nil {
		return fmt.Errorf("Couldn't unpack the injector: %w", err)
	}
	javaw := findJava(base)
	if javaw == "" {
		answer := messageBox("Frayd's injector needs Java 21 (a JDK) to attach to the game, and it isn't installed.\n\n"+
			"Download it now? It's about 190 MB from Adoptium, downloaded once and kept in\n"+base+"\n\n"+
			"It doesn't change any other Java on this PC.", mbYesNo|mbIconQuestion)
		if answer != idYes {
			return nil
		}
		javaw, err = downloadJava(base)
		if err != nil {
			return fmt.Errorf("Couldn't download Java: %w", err)
		}
	}
	command := exec.Command(javaw, "-jar", jarPath)
	command.Dir = filepath.Dir(jarPath)
	if err := command.Start(); err != nil {
		return fmt.Errorf("Couldn't start Java: %w", err)
	}
	return nil
}

func dataDir() (string, error) {
	local := os.Getenv("LOCALAPPDATA")
	if local == "" {
		cache, err := os.UserCacheDir()
		if err != nil {
			return "", err
		}
		local = cache
	}
	base := filepath.Join(local, "Frayd")
	return base, os.MkdirAll(base, 0o755)
}

func writeJar(base string) (string, error) {
	sum := sha256.Sum256(jar)
	name := "frayd-" + hex.EncodeToString(sum[:6]) + ".jar"
	dir := filepath.Join(base, "injector")
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return "", err
	}
	path := filepath.Join(dir, name)
	if info, err := os.Stat(path); err != nil || info.Size() != int64(len(jar)) {
		temp := path + ".part"
		if err := os.WriteFile(temp, jar, 0o644); err != nil {
			return "", err
		}
		if err := os.Rename(temp, path); err != nil {
			return "", err
		}
	}
	if entries, err := os.ReadDir(dir); err == nil {
		for _, entry := range entries {
			if entry.Name() != name && strings.HasPrefix(entry.Name(), "frayd-") {
				os.Remove(filepath.Join(dir, entry.Name()))
			}
		}
	}
	return path, nil
}

func findJava(base string) string {
	homes := []string{filepath.Join(base, jdkFolder), os.Getenv("JAVA_HOME")}
	if path, err := exec.LookPath("javaw.exe"); err == nil {
		if real, err := filepath.EvalSymlinks(path); err == nil {
			path = real
		}
		homes = append(homes, filepath.Dir(filepath.Dir(path)))
	}
	patterns := []string{`Eclipse Adoptium\jdk-*`, `Java\jdk*`, `Microsoft\jdk-*`, `Zulu\zulu*`, `Amazon Corretto\jdk*`, `BellSoft\LibericaJDK-*`}
	for _, root := range []string{os.Getenv("ProgramW6432"), os.Getenv("ProgramFiles")} {
		if root == "" {
			continue
		}
		for _, pattern := range patterns {
			matches, _ := filepath.Glob(filepath.Join(root, pattern))
			homes = append(homes, matches...)
		}
	}
	if home, err := os.UserHomeDir(); err == nil {
		matches, _ := filepath.Glob(filepath.Join(home, ".jdks", "*"))
		homes = append(homes, matches...)
	}
	for _, home := range homes {
		if home != "" && isJdk(home) {
			return filepath.Join(home, "bin", "javaw.exe")
		}
	}
	return ""
}

func isJdk(home string) bool {
	if _, err := os.Stat(filepath.Join(home, "bin", "javaw.exe")); err != nil {
		return false
	}
	release, err := os.ReadFile(filepath.Join(home, "release"))
	if err != nil {
		return false
	}
	version, modules := "", ""
	for _, line := range strings.Split(string(release), "\n") {
		key, value, found := strings.Cut(strings.TrimSpace(line), "=")
		if !found {
			continue
		}
		value = strings.Trim(value, `"`)
		switch key {
		case "JAVA_VERSION":
			version = value
		case "MODULES":
			modules = value
		}
	}
	digits := strings.IndexFunc(version, func(r rune) bool { return r < '0' || r > '9' })
	if digits < 0 {
		digits = len(version)
	}
	major, _ := strconv.Atoi(version[:digits])
	if major < javaMajor {
		return false
	}
	for _, module := range strings.Fields(modules) {
		if module == "jdk.attach" {
			return true
		}
	}
	return false
}

func downloadJava(base string) (string, error) {
	console := openConsole()
	if console != nil {
		defer closeConsole(console)
	}
	say := func(format string, args ...any) {
		if console != nil {
			fmt.Fprintf(console, format, args...)
		}
	}
	say("Frayd Injector: getting Java 21 (one time only)\n\nFinding the latest Java 21...\n")
	response, err := http.Get(assetsURL)
	if err != nil {
		return "", err
	}
	var assets []asset
	err = json.NewDecoder(response.Body).Decode(&assets)
	response.Body.Close()
	if err != nil {
		return "", err
	}
	if len(assets) == 0 || assets[0].Binary.Package.Link == "" {
		return "", errors.New("Adoptium didn't list a Java 21 download")
	}
	pkg := assets[0].Binary.Package

	zipPath := filepath.Join(base, jdkFolder+".zip")
	if err := fetch(pkg.Link, zipPath, pkg.Checksum, pkg.Size, say); err != nil {
		os.Remove(zipPath)
		return "", err
	}
	defer os.Remove(zipPath)

	say("\nUnpacking...\n")
	partial := filepath.Join(base, jdkFolder+".partial")
	target := filepath.Join(base, jdkFolder)
	os.RemoveAll(partial)
	if err := extract(zipPath, partial); err != nil {
		os.RemoveAll(partial)
		return "", err
	}
	os.RemoveAll(target)
	if err := os.Rename(partial, target); err != nil {
		return "", err
	}
	if !isJdk(target) {
		return "", errors.New("the downloaded Java doesn't look like a Java 21 JDK")
	}
	say("Done, opening the injector.\n")
	return filepath.Join(target, "bin", "javaw.exe"), nil
}

func fetch(url, path, checksum string, size int64, say func(string, ...any)) error {
	response, err := http.Get(url)
	if err != nil {
		return err
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		return fmt.Errorf("download failed: %s", response.Status)
	}
	if size <= 0 {
		size = response.ContentLength
	}
	file, err := os.Create(path)
	if err != nil {
		return err
	}
	hash := sha256.New()
	buffer := make([]byte, 256*1024)
	var done int64
	lastPercent := -1
	for {
		n, readErr := response.Body.Read(buffer)
		if n > 0 {
			if _, err := file.Write(buffer[:n]); err != nil {
				file.Close()
				return err
			}
			hash.Write(buffer[:n])
			done += int64(n)
			if size > 0 {
				if percent := int(done * 100 / size); percent != lastPercent {
					lastPercent = percent
					say("\rDownloading Java 21... %3d%%  (%d / %d MB)", percent, done>>20, size>>20)
				}
			}
		}
		if readErr == io.EOF {
			break
		}
		if readErr != nil {
			file.Close()
			return readErr
		}
	}
	if err := file.Close(); err != nil {
		return err
	}
	if checksum != "" && !strings.EqualFold(hex.EncodeToString(hash.Sum(nil)), checksum) {
		return errors.New("the download was corrupted (checksum mismatch), try again")
	}
	return nil
}

func extract(zipPath, dest string) error {
	reader, err := zip.OpenReader(zipPath)
	if err != nil {
		return err
	}
	defer reader.Close()
	root := filepath.Clean(dest) + string(os.PathSeparator)
	for _, entry := range reader.File {
		_, rel, found := strings.Cut(entry.Name, "/")
		if !found || rel == "" {
			continue
		}
		target := filepath.Join(dest, filepath.FromSlash(rel))
		if !strings.HasPrefix(target, root) {
			return fmt.Errorf("unexpected path in the download: %s", entry.Name)
		}
		if entry.FileInfo().IsDir() {
			if err := os.MkdirAll(target, 0o755); err != nil {
				return err
			}
			continue
		}
		if err := os.MkdirAll(filepath.Dir(target), 0o755); err != nil {
			return err
		}
		if err := extractFile(entry, target); err != nil {
			return err
		}
	}
	return nil
}

func extractFile(entry *zip.File, target string) error {
	in, err := entry.Open()
	if err != nil {
		return err
	}
	defer in.Close()
	out, err := os.Create(target)
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		out.Close()
		return err
	}
	return out.Close()
}

func openConsole() *os.File {
	kernel32.NewProc("AllocConsole").Call()
	text, _ := syscall.UTF16PtrFromString(title)
	kernel32.NewProc("SetConsoleTitleW").Call(uintptr(unsafe.Pointer(text)))
	console, err := os.OpenFile("CONOUT$", os.O_WRONLY, 0)
	if err != nil {
		return nil
	}
	return console
}

func closeConsole(console *os.File) {
	console.Close()
	kernel32.NewProc("FreeConsole").Call()
}

func messageBox(text string, flags uintptr) int {
	body, _ := syscall.UTF16PtrFromString(text)
	caption, _ := syscall.UTF16PtrFromString(title)
	result, _, _ := user32.NewProc("MessageBoxW").Call(0, uintptr(unsafe.Pointer(body)), uintptr(unsafe.Pointer(caption)), flags)
	return int(result)
}
