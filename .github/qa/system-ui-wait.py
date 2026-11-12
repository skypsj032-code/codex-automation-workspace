"""Dismiss emulator OS UI/launcher ANRs, never an app ANR."""
import re
import sys
import xml.etree.ElementTree as ET
try:
    nodes=list(ET.parse(sys.argv[1]).iter('node'))
    if any(n.get('text','') in ("System UI isn't responding", "Quickstep isn't responding") for n in nodes):
        for n in nodes:
            if n.get('text')=='Wait':
                b=[int(x) for x in re.findall(r'\d+',n.get('bounds',''))]
                if len(b)==4:
                    print((b[0]+b[2])//2,(b[1]+b[3])//2)
                    break
except (OSError,ET.ParseError):
    pass
