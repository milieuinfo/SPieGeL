# SPieGeL

**SPieGeL** is an open-source, configurable Linked Data publishing server. Every resource is served in the representation the client asks for: HTML for people, and Turtle, RDF/XML, N-Triples, JSON-LD or RDF/JSON for machines.

> *Spiegel* is Dutch for *mirror*. A mirror shows the same thing in a different form, which is what content negotiation does for a resource on `/doc/` and `/ns/`. The capitals honour the founders (**S**tijn, **Pie**ter and **Ge**ert), and the **L** stands for Linked Data.

!!! info "Status"
    Early development, not ready for production. [Feature 001](specs/001-dereference-resource-as-rdf/spec.md), describing a resource in five RDF formats, is built.

## Where to start

- **[Analysis](analysis/README.md)**: why SPieGeL exists, what its predecessor does, what SPieGeL must do, and how it compares with existing tools.
- **[Architecture decisions](adr/README.md)**: the decisions taken so far, and why.
- **[Source code](https://github.com/milieuinfo/SPieGeL)** on GitHub.
- **[Contributing](https://github.com/milieuinfo/SPieGeL/blob/main/CONTRIBUTING.md)**: how to set up, run, debug and test SPieGeL on your own machine.

## Licence

[MIT](https://github.com/milieuinfo/SPieGeL/blob/main/LICENSE) © 2026 Vlaamse Overheid, Departement Omgeving.
