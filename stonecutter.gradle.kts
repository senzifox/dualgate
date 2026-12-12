stonecutter active "26.4-fabric"

stonecutter parameters {
	val (minecraft, loader) = current.project.split('-', limit = 2)

	properties {
		tags(minecraft, loader)
	}

	constants {
		match(loader, "fabric")
	}
}
