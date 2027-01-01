# Code signing policy

Releases of the Windows app are not code signed yet, so Windows warns on first run. Each release carries `SHA256SUMS.txt` with the checksum of each download, and `SHA256SUMS.txt.sig`, a signature of that list made with Edgepad's own update key.

Edgepad is applying to SignPath Foundation for a free certificate. Once approved: free code signing provided by [SignPath.io](https://about.signpath.io), certificate by [SignPath Foundation](https://signpath.org).

What will be signed: Windows files built by GitHub Actions from Edgepad's [public repository](https://github.com/akshit-bansal11/edgepad). Third-party files are not signed with this certificate.

Committers and reviewers, and approver: [akshit-bansal11](https://github.com/akshit-bansal11). Each signing is approved by hand.

Privacy: [what Edgepad uses](DATA-AND-PERMISSIONS.md). By itself, Edgepad goes to the internet only to ask github.com for the newest version, which you can turn off, and to fetch a site's icon for a macro that opens a web address and has no icon of its own.

To report a problem with a signed file, open a [security advisory](https://github.com/akshit-bansal11/edgepad/security/advisories/new) on GitHub. If you cannot use GitHub, email [support@getedgepad.com](mailto:support@getedgepad.com).
