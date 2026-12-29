"""Plays one file on a DLNA receiver and waits until it really plays: dlna-send.py http://host:port/dlna.xml http://…/film.mp4
Used by tools/tv-smoke.sh; needs only Python."""
import re, sys, time, urllib.parse, urllib.request
from xml.sax.saxutils import escape

desc, url = sys.argv[1:3]
service = "urn:schemas-upnp-org:service:AVTransport:1"
xml = urllib.request.urlopen(desc, timeout=10).read().decode()
control = next(re.search("<controlURL>(.*?)<", s)[1] for s in re.findall("<service>.*?</service>", xml, re.S) if "AVTransport" in s)


def call(action, body=""):
    soap = ('<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>'
            f'<u:{action} xmlns:u="{service}"><InstanceID>0</InstanceID>{body}</u:{action}></s:Body></s:Envelope>')
    request = urllib.request.Request(urllib.parse.urljoin(desc, control), soap.encode(),
                                     {"Content-Type": 'text/xml; charset="utf-8"', "SOAPACTION": f'"{service}#{action}"'})
    return urllib.request.urlopen(request, timeout=10).read().decode()


meta = ('<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" '
        'xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="1" parentID="0" restricted="1"><dc:title>Test</dc:title>'
        f'<upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:video/mp4:*">{escape(url)}</res></item></DIDL-Lite>')
call("SetAVTransportURI", f"<CurrentURI>{escape(url)}</CurrentURI><CurrentURIMetaData>{escape(meta)}</CurrentURIMetaData>")
call("Play", "<Speed>1</Speed>")
state = at = ""
for _ in range(30):
    time.sleep(1)
    state = re.search("<CurrentTransportState>(.*?)<", call("GetTransportInfo"))[1]
    at = re.search("<RelTime>(.*?)<", call("GetPositionInfo"))[1]
    if state == "PLAYING" and at > "0:00:02":
        print(f"plays, at {at}")
        sys.exit(0)
sys.exit(f"does not play: {state} at {at}")
