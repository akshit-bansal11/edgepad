# winget

The manifest that puts the laptop app in the Windows Package Manager as `AkshitBansal.Edgepad`. From 6.0.0 it is an `inno` package: winget downloads the release's `Edgepad-<version>-setup.exe` and runs it silently, per user. `3.2.0` is the earlier `portable` form.

The files here are a record of what was submitted. winget does not read them from this repository; a package exists once a pull request adding them is merged into [microsoft/winget-pkgs](https://github.com/microsoft/winget-pkgs). Submitting is the maintainer's to do, because the pull request is opened from his account.

## Submitting

```bash
winget validate --manifest packaging/winget/6.0.0
bash packaging/winget/submit.sh 6.0.0
```

`submit.sh` forks `winget-pkgs` if there is no fork yet, writes the three files to a branch of it through the GitHub API, and opens the pull request with `gh`. Nothing is cloned. Microsoft's `wingetcreate` does the same job and is not used here, because it needs the .NET runtime.

On the pull request, a bot asks for Microsoft's Contributor License Agreement the first time; it is signed by replying there. Microsoft's checks then download and scan the exe, and a person approves a new package.

## Each later release

Copy the newest folder to one named for the new version, and in its three files change `PackageVersion`, the version in `InstallerUrl` and `ReleaseNotesUrl`, `ReleaseDate`, and `InstallerSha256`, which is the setup's line in the release's `SHA256SUMS.txt`, in capitals (`6.0.0` holds zeros until then; add its `ReleaseDate` too). Then validate and submit as above.

## Not yet known

None of this has been through Microsoft's checks, so these are open until the first submission:

- **Whether an unsigned setup passes.** Neither the setup nor `Edgepad.exe` is code-signed, and the validation run includes a malware scan and a SmartScreen check.
