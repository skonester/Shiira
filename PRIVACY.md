# Shiira Browser Privacy Policy

**Effective date: December 20, 2026**

This policy describes how the Shiira desktop browser (“Shiira”) handles
information. Shiira is maintained by the Shiira Project. Questions about this
policy can be sent to [skonester@users.noreply.github.com](mailto:skonester@users.noreply.github.com).

## Summary

Shiira does not require an account and does not operate a service that collects
your browsing activity. Browser data is generally stored on your device. When
you browse websites or choose online features, information is sent to the
websites or service providers needed to fulfill those requests.

## Information stored on your device

Depending on the features you use, Shiira stores browser data in its local
application profile. This may include browsing history, bookmarks, open-tab
and session information, downloads, preferences, site permissions, cookies,
website storage, extension data, notes, and cached content. Passwords saved in
Shiira are protected using the operating system's credential storage.

Shiira may also keep application logs and temporary diagnostic information
locally. You can clear browsing data using Shiira's privacy controls. Removing
Shiira may not remove its profile data; you may need to delete that data
separately using your operating system.

Private tabs are intended to keep their browsing data out of the regular
profile's saved history and session. They do not make your network activity
anonymous: websites, internet providers, and other services contacted while
browsing may still receive information about those requests.

## Information sent to websites and service providers

When you visit a website, that website receives the information necessary to
serve the page, such as your network address, request data, and any information
you choose to submit. Websites may use cookies or other technologies according
to their own privacy policies. Embedded content and links may also contact
third parties.

Shiira makes network requests for certain features:

- **Search:** When you use an online search provider, your query is sent to
  that provider. Depending on your selection, this may be Brave Search, Scira,
  DuckDuckGo, or that provider's website. If online suggestions are enabled
  and configured, typed text may be sent to Brave Search for suggestions.
- **Search API credentials:** Brave Search and Scira API keys you add are kept
  in your operating system's credential storage and sent to the selected
  provider with applicable API requests. Shiira does not bundle shared API
  keys. Providers may process queries and credentials under their own terms
  and privacy policies and may apply their own usage limits or charges.
- **YouTube playback:** If you use Shiira's YouTube playback features, Shiira
  contacts YouTube and its delivery services to obtain playback information
  and media. YouTube/Google may process request information under its own
  policies.
- **Encrypted DNS:** If you enable Shiira's DNS-over-HTTPS feature, DNS
  lookups may be sent to Cloudflare's DNS service. This does not make other
  browser traffic anonymous.
- **Ad-blocking filter lists:** Shiira periodically downloads filter-list
  updates from the list providers. Those providers receive the ordinary
  network information associated with the download.
- **Application updates:** When Shiira checks for or downloads an update, it
  contacts the configured release/update service. Update downloads are
  initiated by Shiira's update controls.
- **Devices (optional, off by default):** If you turn on Devices in
  Settings, Shiira creates a device key on your computer and connects to the
  PeerPayload Connect hosted mailbox (`peerpayload-connect-mailbox.onrender.com`,
  not operated by the Shiira Project) to exchange messages with the
  devices you pair. Pages you choose to send (their address and title) and
  pairing messages are end-to-end encrypted before they leave your device, so
  the mailbox cannot read them. It does see your network address, your
  device's public key, message sizes and when messages are sent. The device
  name you choose is shown to devices you pair with. Private tabs are never
  sent. Turning Devices off disconnects from the mailbox.
- **Extensions:** Extensions you install may access information or contact
  services according to the permissions you grant and their own functionality.
  Their developers' privacy policies apply to their handling of information.

These requests are made to provide the feature you selected or to keep the
browser and its filter lists current. The Shiira Project does not operate
these independent providers. Their use of request information is governed by
their own policies.

## Diagnostics and analytics

Shiira does not operate a service that receives browsing analytics, crash
reports, or YouTube playback diagnostics. YouTube playback diagnostics are
collected locally in memory while playback is active and are not automatically
written to disk or uploaded. You may explicitly export a playback report; the
exported file can contain playback state and request outcome information.
Review it before sharing it with anyone.

## Sharing and sale

The Shiira Project does not sell personal information or receive browsing
history through Shiira. Information is shared with external services when
needed for the feature or website you use, as described above. If you choose
to send logs or diagnostic files to the project when reporting an issue, those
files may contain technical details; review them before sending.

## Your choices

You can choose which search provider to use, disable online suggestions, remove
saved search API keys, use private tabs, clear browsing data, manage site
permissions, and choose whether to export playback diagnostics. You can also
avoid optional online features. Websites and third-party services have their
own controls for data they collect directly.

## Changes and contact

This policy may be updated as Shiira's features change. The latest version is
published in the [Shiira source repository](https://github.com/skonester/Shiira/blob/main/PRIVACY.md).
For questions about this policy, contact
[skonester@users.noreply.github.com](mailto:skonester@users.noreply.github.com).
