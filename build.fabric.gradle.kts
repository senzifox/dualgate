plugins {
	id("dev.kikugie.loom-back-compat")
}

version = sc.properties["mod.version"]
base.archivesName = "${sc.properties["mod.id"]}-fabric-${sc.current.version}"

val requiredJava = JavaVersion.VERSION_25

loom {
	runConfigs.all {
		runDirectory = rootProject.file("run")
	}
}

dependencies {
	minecraft("com.mojang:minecraft:${sc.current.version}")
	loomx.applyMojangMappings()

	modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")

	testImplementation(platform("org.junit:junit-bom:5.13.4"))
	testImplementation("org.junit.jupiter:junit-jupiter")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	testRuntimeOnly("org.xerial:sqlite-jdbc:3.50.3.0")
}

java {
	withSourcesJar()
	sourceCompatibility = requiredJava
	targetCompatibility = requiredJava
}

tasks {
	withType<JavaCompile>().configureEach {
		options.encoding = "UTF-8"
		options.release = requiredJava.majorVersion.toInt()
	}

	test {
		useJUnitPlatform()
	}

	processResources {
		val expansions = mapOf(
			"version" to sc.properties["mod.version"],
			"minecraft" to sc.properties["mod.mc_compat"],
			"fabric_api" to sc.properties["deps.fabric_api"].substringBefore('+'),
			"java" to requiredJava.majorVersion,
		)
		inputs.properties(expansions)
		filesMatching("fabric.mod.json") { expand(expansions) }
		filesMatching("*.mixins.json") { expand(expansions) }
	}

	withType<Jar> {
		val modId = sc.properties["mod.id"]
		inputs.property("modId", modId)
		from(rootProject.file("LICENSE")) { rename { "${it}_$modId" } }
	}

	register<Copy>("collectJars") {
		group = "build"
		from(loomx.modJar.flatMap { it.archiveFile }, loomx.modSourcesJar.flatMap { it.archiveFile })
		into(rootProject.layout.buildDirectory.dir("libs"))
	}
}
