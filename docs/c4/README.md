# C4 model

One model, several views: [`workspace.dsl`](workspace.dsl) ([Structurizr DSL](https://docs.structurizr.com/dsl)).

| View | Image |
|------|-------|
| System context | [SVG](images/structurizr-SystemContext.svg) |
| Containers | [SVG](images/structurizr-Containers.svg) |
| Components of the claimbridge service | [SVG](images/structurizr-Components.svg) |
| Local deployment | [SVG](images/structurizr-LocalDeployment.svg) |

## Edit and render

- Browse interactively: `docker run -it --rm -p 8080:8080 -v "$PWD":/usr/local/structurizr structurizr/structurizr local`, then open http://localhost:8080
- Regenerate the images after editing: `./render.sh` (Structurizr export to C4-PlantUML, rendered with PlantUML)
