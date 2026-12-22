# V1 Gap G-15: the Website triples written after a deposit

TechSpec V1 says the deposit's IR item URI becomes a Website (vcard webpage) on the existing
publication, written by reusing Vitro's `AddEditWebpageFormGenerator`, and calls the exact
mechanism and triple shape Gap G-15.

## What the spike does

There is no VIVO instance in this POC. `PublicationWebpageWriter` prints the shape the spec
describes, as Turtle, after a successful deposit:

```turtle
<publication> obo:ARG_2000028 <vcard-node> .
<vcard-node> a vcard:Kind ;
    obo:ARG_2000029 <publication> ;
    vcard:hasURL <url-node> .
<url-node> a vcard:URL ;
    vcard:url "<IR item URI>"^^xsd:anyURI ;
    rdfs:label "<endpoint Website Link Text>" ;
    vivo:rank 1 .
```

## Not confirmed

- Whether Vitro types the contact node for a publication as `vcard:Kind` or another vcard
  class, and whether it adds `vivo:rank` or a URL type.
- How new node IRIs are minted. The spike uses the publication's namespace plus a random id;
  VIVO mints them with its own default namespace.

A VIVO developer should compare this with the triples the built-in "Add a Website" form writes
on VIVO 1.15 before the real feature is built. Nothing here was run against VIVO.
