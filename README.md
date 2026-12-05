# IPWHOIS.net IP Lookup for JetBrains IDEs

Logs, firewall rules, nginx configs and incident notes are full of IP addresses. This plugin tells you who is behind one without leaving IntelliJ IDEA, PyCharm, WebStorm, GoLand, PhpStorm, Rider or any other JetBrains IDE.

## What it does

**Hover an IP address.** Rest the mouse on any public IPv4 or IPv6 address in an editor or in the Run console and a small card shows:

* the network that owns it and its AS number
* the organization, when it differs from the network name
* city, region and country
* the type of network: hosting, ISP, mobile, business, education and so on
* whether the address is on the IPWHOIS.net blacklist
* a link to the full report on ipwhois.net

**Look up anything.** Select an IP, a domain or a URL and choose *Look Up IP or Domain* from the right-click menu or the *Tools* menu. With nothing selected it asks for an address. The answer appears as a notification with buttons to open the full report or copy the result.

## Free to use

No sign-up. You get 200 lookups a day from your connection. A free API key from [ipwhois.net/account/api](https://ipwhois.net/account/api) raises it to 1,000 a day. Paste it in *Settings | Tools | IPWHOIS.net*. The key is kept in the IDE password store.

Results are kept in memory for a day, so hovering the same address again costs nothing.

## Privacy

The plugin only talks to `ipwhois.net`, and only when you hover a public IP address or run the lookup action. It sends that one address or domain and nothing else: not the file name, not the surrounding text.

Private and reserved addresses (10.x, 192.168.x, 127.0.0.1, fc00::/7 and similar) are recognised locally and never sent. To send nothing on hover, turn the hover card off in the settings and use the action only.

ipwhois.net does not keep the addresses you look up. Details: [privacy policy](https://ipwhois.net/privacy-policy).

## Building

JDK 21 and Gradle 8.10 or newer.

```
gradle test buildPlugin       # build/distributions/ipwhois-net-jetbrains-<version>.zip
gradle verifyPlugin           # checks against recent IDE versions
gradle runIde                 # starts a sandbox IDE with the plugin
```

## Feedback

Wrong result or an idea? Write to info@ipwhois.net.

## License

MIT
