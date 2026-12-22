#!/usr/bin/env python3
# SPDX-License-Identifier: ECL-2.0
"""Writes the fictional sample files the Package C demo deposits.

sample-data/rao-tidal-marsh-2024.pdf   a one-page PDF (fictional paper)
sample-data/rao-tidal-marsh-mets.zip   a DSpace METS SIP holding that PDF and MODS metadata
All names and content are made up.
"""
import hashlib
import pathlib
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "sample-data"
TITLE = "Tidal marsh field notes, 1971-1979: a reading"


def pdf_bytes(lines):
    text = "BT /F1 14 Tf 72 740 Td 18 TL " + " ".join(
        "(" + l.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)") + ") '" for l in lines
    ) + " ET"
    objs = [
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R "
        b"/Resources << /Font << /F1 5 0 R >> >> >>",
        b"<< /Length " + str(len(text)).encode() + b" >>\nstream\n" + text.encode("latin-1") + b"\nendstream",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        b"<< /Title (" + TITLE.encode("latin-1") + b") /Author (Meera Rao, fictional) >>",
    ]
    out = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
    offsets = []
    for i, o in enumerate(objs, start=1):
        offsets.append(len(out))
        out += f"{i} 0 obj\n".encode() + o + b"\nendobj\n"
    xref = len(out)
    out += f"xref\n0 {len(objs) + 1}\n0000000000 65535 f \n".encode()
    for off in offsets:
        out += f"{off:010d} 00000 n \n".encode()
    out += f"trailer\n<< /Size {len(objs) + 1} /Root 1 0 R /Info 6 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    return bytes(out)


def mets_xml(pdf_name, pdf):
    md5 = hashlib.md5(pdf).hexdigest()
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<mets xmlns="http://www.loc.gov/METS/" xmlns:xlink="http://www.w3.org/1999/xlink"
      xmlns:mods="http://www.loc.gov/mods/v3" ID="sip-rao-2024" OBJID="sip-rao-2024"
      LABEL="DSpace SIP" PROFILE="DSpace METS SIP Profile 1.0">
  <metsHdr CREATEDATE="2026-12-18T00:00:00Z">
    <agent ROLE="CUSTODIAN" TYPE="ORGANIZATION"><name>Fictional University Library</name></agent>
  </metsHdr>
  <dmdSec ID="dmd_1">
    <mdWrap MDTYPE="MODS">
      <xmlData>
        <mods:mods>
          <mods:titleInfo><mods:title>{TITLE} (METS package)</mods:title></mods:titleInfo>
          <mods:name><mods:namePart>Rao, Meera (fictional)</mods:namePart>
            <mods:role><mods:roleTerm type="text">author</mods:roleTerm></mods:role></mods:name>
          <mods:originInfo><mods:dateIssued encoding="iso8601">2024-03</mods:dateIssued></mods:originInfo>
          <mods:abstract>A fictional paper packaged as a METS SIP for the POC.</mods:abstract>
        </mods:mods>
      </xmlData>
    </mdWrap>
  </dmdSec>
  <fileSec>
    <fileGrp USE="CONTENT">
      <file ID="file_1" MIMETYPE="application/pdf" CHECKSUM="{md5}" CHECKSUMTYPE="MD5" SIZE="{len(pdf)}">
        <FLocat LOCTYPE="URL" xlink:href="{pdf_name}"/>
      </file>
    </fileGrp>
  </fileSec>
  <structMap ID="struct_1" LABEL="DSpace" TYPE="LOGICAL">
    <div ID="div_1" DMDID="dmd_1" TYPE="DSpace Item">
      <div ID="div_2" TYPE="DSpace Content Bitstream"><fptr FILEID="file_1"/></div>
    </div>
  </structMap>
</mets>
"""


def main():
    OUT.mkdir(exist_ok=True)
    pdf = pdf_bytes([TITLE, "Meera Rao and Daniel Okafor (both fictional)", "",
                     "This is a made-up paper used only to test SWORD deposit.",
                     "Unofficial pre-bid prototype by TechTose. Fictional data."])
    pdf_path = OUT / "rao-tidal-marsh-2024.pdf"
    pdf_path.write_bytes(pdf)
    zip_path = OUT / "rao-tidal-marsh-mets.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr(zipfile.ZipInfo("mets.xml", (2026, 12, 18, 0, 0, 0)), mets_xml(pdf_path.name, pdf))
        z.writestr(zipfile.ZipInfo(pdf_path.name, (2026, 12, 18, 0, 0, 0)), pdf)
    print(pdf_path.relative_to(ROOT))
    print(zip_path.relative_to(ROOT))


if __name__ == "__main__":
    main()
