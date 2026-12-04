Glimmer v0.4.1: a fix for the Claude connection. **Still not tested on a phone**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

### Install
Download `Glimmer-v0.4.1.apk` below and open it. It installs over older versions (same signing key), so your settings stay. Restart the filter afterwards.

### What's fixed
- **Claude connection:** Glimmer's built-in server now understands requests whose body arrives in chunks (which a tunnel or proxy may send). Before, such a request looked empty and got an error reply, so Claude said it couldn't reach Glimmer.
- **Easier to diagnose:** every request to the Claude connection is now noted in the debug log (method, path, answer code, size and the caller's name; never your token or any pictures). Look for lines starting with `MCP:` under Help > Show log.
