pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PDFHelperr"

include(":app")

include(":core:common")
include(":core:ui")
include(":core:database")
include(":core:datastore")
include(":core:network")
include(":core:security")
include(":core:filemanager")
include(":core:testing")

include(":domain:model")
include(":domain:repository")
include(":domain:usecase")
include(":domain:entitlement")

include(":data:mapper")
include(":data:local")
include(":data:remote")
include(":data:repository")

include(":pdfengine:validation")
include(":pdfengine:viewer")
include(":pdfengine:manipulation")
include(":pdfengine:annotation")
include(":pdfengine:security")

include(":monetization:consent")
include(":monetization:ads")
include(":monetization:billing")

include(":feature:home")
include(":feature:viewer")
include(":feature:merge")
include(":feature:split")
include(":feature:compress")
include(":feature:scanner")
include(":feature:ocr")
include(":feature:editor")
include(":feature:security")
include(":feature:subscription")
include(":feature:settings")
include(":feature:history")
