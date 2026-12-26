# C4 model

One model, several views: [`workspace.dsl`](workspace.dsl) ([Structurizr DSL](https://docs.structurizr.com/dsl)).

| View | Image |
|------|-------|
| System context | [SVG](images/structurizr-SystemContext.svg) |
| Containers | [SVG](images/structurizr-Containers.svg) |
| Components of the claimbridge service | [SVG](images/structurizr-Components.svg) |
| Local deployment | [SVG](images/structurizr-LocalDeployment.svg) |

## Edit and render

- Browse while editing: in this folder run `docker run -it --rm -u "$(id -u):$(id -g)" -p 8080:8080 -v "$PWD":/usr/local/structurizr structurizr/structurizr local`, open http://localhost:8080, edit `workspace.dsl` in your editor and reload the browser after saving
- Regenerate the images after editing: `./render.sh` (Structurizr export to C4-PlantUML, rendered with PlantUML)
