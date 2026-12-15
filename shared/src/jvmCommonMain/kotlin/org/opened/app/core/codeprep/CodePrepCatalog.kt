package org.opened.app.core.codeprep

import org.opened.app.core.database.entity.CodePrepCategory

data class CodePrepTopicPreset(
    val id: String,
    val label: String,
    val language: String,
    val category: CodePrepCategory,
    val promptGuidance: String
)

object CodePrepCatalog {
    val presets: List<CodePrepTopicPreset> = listOf(
        // Programming Languages
        CodePrepTopicPreset(
            id = "lang_python",
            label = "Python",
            language = "python",
            category = CodePrepCategory.LANGUAGES,
            promptGuidance = "Python 3 functions, collections, comprehensions, error handling, JSON parsing, and algorithmic helpers."
        ),
        CodePrepTopicPreset(
            id = "lang_kotlin",
            label = "Kotlin",
            language = "kotlin",
            category = CodePrepCategory.LANGUAGES,
            promptGuidance = "Kotlin idiomatic data classes, sealed hierarchies, collection pipelines, null safety, and clean helper functions."
        ),
        CodePrepTopicPreset(
            id = "lang_java",
            label = "Java",
            language = "java",
            category = CodePrepCategory.LANGUAGES,
            promptGuidance = "Java 21 streams, collections, records, exception handling, and OOP method completion."
        ),
        CodePrepTopicPreset(
            id = "lang_typescript",
            label = "TypeScript / JS",
            language = "typescript",
            category = CodePrepCategory.LANGUAGES,
            promptGuidance = "TypeScript / JavaScript async functions, interfaces, array transforms, and API handler validation."
        ),
        CodePrepTopicPreset(
            id = "lang_go",
            label = "Go",
            language = "go",
            category = CodePrepCategory.LANGUAGES,
            promptGuidance = "Go structs, slices/maps, explicit error returns, HTTP handlers, and concurrency patterns."
        ),
        CodePrepTopicPreset(
            id = "lang_rust",
            label = "Rust",
            language = "rust",
            category = CodePrepCategory.LANGUAGES,
            promptGuidance = "Rust ownership, Result/Option combinators, iterators, and pattern matching."
        ),
        CodePrepTopicPreset(
            id = "lang_bash",
            label = "Bash / Shell",
            language = "bash",
            category = CodePrepCategory.LANGUAGES,
            promptGuidance = "POSIX/Bash operational scripts, safe quoting, exit codes, loops, grep/awk pipelines, and log parsing."
        ),
        // YAML & CI/CD
        CodePrepTopicPreset(
            id = "yaml_basics",
            label = "YAML & Anchors",
            language = "yaml",
            category = CodePrepCategory.YAML_CICD,
            promptGuidance = "YAML mappings, lists, multiline block scalars, anchors/aliases, and configuration schemas."
        ),
        CodePrepTopicPreset(
            id = "yaml_github_actions",
            label = "GitHub Actions CI/CD",
            language = "yaml",
            category = CodePrepCategory.YAML_CICD,
            promptGuidance = "GitHub Actions workflows: triggers, permissions, matrix builds, caching, secrets, and artifact upload."
        ),
        CodePrepTopicPreset(
            id = "yaml_compose",
            label = "Docker Compose",
            language = "yaml",
            category = CodePrepCategory.YAML_CICD,
            promptGuidance = "Docker Compose services, healthchecks, depends_on conditions, volumes, networks, and env vars."
        ),
        CodePrepTopicPreset(
            id = "yaml_ansible_helm",
            label = "Ansible & Helm Values",
            language = "yaml",
            category = CodePrepCategory.YAML_CICD,
            promptGuidance = "Ansible playbooks/tasks/handlers and Helm chart values.yaml configuration overrides."
        ),
        // Kubernetes
        CodePrepTopicPreset(
            id = "k8s_workloads",
            label = "K8s Deployments & Services",
            language = "kubernetes",
            category = CodePrepCategory.KUBERNETES,
            promptGuidance = "Kubernetes Deployments, ReplicaSets, selector matchLabels, ClusterIP/NodePort Services, and rolling updates."
        ),
        CodePrepTopicPreset(
            id = "k8s_reliability",
            label = "K8s Probes, Resources & HPA",
            language = "kubernetes",
            category = CodePrepCategory.KUBERNETES,
            promptGuidance = "Readiness/liveness/startup probes, CPU/memory requests and limits, HorizontalPodAutoscaler, and PDBs."
        ),
        CodePrepTopicPreset(
            id = "k8s_security",
            label = "K8s Ingress, RBAC & NetworkPolicy",
            language = "kubernetes",
            category = CodePrepCategory.KUBERNETES,
            promptGuidance = "Ingress routing/TLS, ConfigMaps, Secret references, Role/RoleBinding RBAC, and NetworkPolicy rules."
        ),
        // Terraform / IaC
        CodePrepTopicPreset(
            id = "tf_basics",
            label = "Terraform Variables, Locals & Outputs",
            language = "terraform",
            category = CodePrepCategory.TERRAFORM_IAC,
            promptGuidance = "HCL terraform/provider blocks, typed variables with validation, locals, outputs, and remote state backends."
        ),
        CodePrepTopicPreset(
            id = "tf_aws_infra",
            label = "Terraform Cloud Infra (VPC, S3, IAM)",
            language = "terraform",
            category = CodePrepCategory.TERRAFORM_IAC,
            promptGuidance = "Terraform AWS VPC/subnets, security groups, S3 encryption/public-access blocks, and least-privilege IAM policies."
        ),
        CodePrepTopicPreset(
            id = "tf_modules",
            label = "Terraform Modules, for_each & Dynamic Blocks",
            language = "terraform",
            category = CodePrepCategory.TERRAFORM_IAC,
            promptGuidance = "Reusable Terraform modules, count vs for_each, dynamic nested blocks, and lifecycle prevent_destroy/create_before_destroy."
        ),
        // Containers & Ops
        CodePrepTopicPreset(
            id = "ops_dockerfile",
            label = "Multi-stage Dockerfile",
            language = "dockerfile",
            category = CodePrepCategory.CONTAINERS_OPS,
            promptGuidance = "Production Dockerfiles with multi-stage builds, non-root USER, caching order, ENV/ARG, and HEALTHCHECK."
        ),
        CodePrepTopicPreset(
            id = "ops_nginx_json",
            label = "Nginx & JSON Schema",
            language = "json",
            category = CodePrepCategory.CONTAINERS_OPS,
            promptGuidance = "JSON config/schema definitions, API payloads, structured config validation, and server config snippets."
        ),
        // SQL
        CodePrepTopicPreset(
            id = "sql_queries",
            label = "SQL Queries, Joins & CTEs",
            language = "sql",
            category = CodePrepCategory.SQL_DATA,
            promptGuidance = "SQLite-compatible SELECT queries, JOINs, GROUP BY/HAVING, CTEs, window functions, and schema DDL."
        )
    )

    fun presetsForCategory(category: CodePrepCategory): List<CodePrepTopicPreset> {
        return presets.filter { it.category == category }.ifEmpty { presets }
    }

    fun normalizeLanguageId(raw: String?): String {
        val cleaned = raw.orEmpty().trim().lowercase()
        return when {
            cleaned in setOf("py", "python3", "python") -> "python"
            cleaned in setOf("kt", "kotlin") -> "kotlin"
            cleaned == "java" -> "java"
            cleaned in setOf("ts", "tsx", "typescript") -> "typescript"
            cleaned in setOf("js", "jsx", "node", "javascript") -> "javascript"
            cleaned in setOf("go", "golang") -> "go"
            cleaned in setOf("rs", "rust") -> "rust"
            cleaned in setOf("sh", "bash", "shell", "zsh") -> "bash"
            cleaned in setOf("k8s", "kubernetes", "helm") -> "kubernetes"
            cleaned in setOf("yml", "yaml") -> "yaml"
            cleaned in setOf("tf", "hcl", "terraform") -> "terraform"
            cleaned in setOf("docker", "dockerfile") -> "dockerfile"
            cleaned in setOf("sql", "sqlite", "postgres", "postgresql", "mysql") -> "sql"
            cleaned in setOf("json", "jsonschema") -> "json"
            cleaned in setOf("c", "cpp", "c++") -> "cpp"
            cleaned.isBlank() -> "python"
            else -> cleaned
        }
    }

    fun defaultIndentSize(language: String): Int {
        return when (normalizeLanguageId(language)) {
            "yaml", "kubernetes", "terraform", "json", "typescript", "javascript" -> 2
            else -> 4
        }
    }

    fun commentPrefix(language: String): String {
        return when (normalizeLanguageId(language)) {
            "python", "yaml", "kubernetes", "terraform", "bash", "dockerfile" -> "# "
            "sql" -> "-- "
            else -> "// "
        }
    }
}
