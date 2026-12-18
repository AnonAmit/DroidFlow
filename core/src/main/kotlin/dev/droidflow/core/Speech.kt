package dev.droidflow.core

/** Routing stays local. Apps come from Android's launcher, never from a model or page. */
data class TargetApp(val id: String, val label: String)
data class Route(val app: TargetApp, val command: String, val launch: Boolean)
private val opening = Regex("""(?i)^(?:open(?: up)?|launch|go (?:to|into)|switch to|use|start) (?:the )?(.+)$""")
fun route(input: String, apps: List<TargetApp>, current: String? = null): Route? {
    val text = input.trim().trimEnd('.').replace(Regex("""(?i)^(?:(?:actually|now|please|can you|could you|i want you to|and|then)[ ,]+)+"""),"")
    val open = opening.matchEntire(text)
    val body = open?.groupValues?.get(1) ?: text
    val choices = apps.filter { Safety.allowedPackage(it.id) && it.label.isNotBlank() }
    fun resolve(pattern: (String) -> String, command: (MatchResult) -> String): Route? {
        val matches = choices.flatMap { app ->
            val names = listOf(app.label, app.label.removePrefix("Google "), app.label.replace("GPT"," GPT"),app.label.replace(" ","")).distinct()
            names.mapNotNull { name ->
                val match = Regex(pattern(Regex.escape(name)), RegexOption.IGNORE_CASE).matchEntire(body)
                match?.let { name.length to Route(app, command(it).ifBlank { "Open" },true) }
            }
        }
        val longest = matches.maxOfOrNull { it.first }
        return matches.filter { it.first == longest }.map { it.second }.distinct().singleOrNull()
    }
    if (open != null) return resolve({
        """$it(?: app)?(?:(?:, | (?:and then|and|then|to) )(?:i want you to )?(.+))?"""
    }) { it.groupValues[1].replace(Regex("""(?i)^(and then|and|then|to) """),"") }
    if (Regex("""(?i)search .+ for .+""").matches(text)) {
        return resolve({ """search $it for (.+)""" }) { "Search for "+it.groupValues[1] }
    }
    if (Regex("""(?i).+ (?:in|on|using) .+""").matches(text)) {
        resolve({ """(.+) (?:in|on|using) (?:the )?$it(?: app)?""" }) { it.groupValues[1] }?.let { return it }
    }
    if (text.startsWith("in ",true))
        return resolve({ """in $it(?: app)?[ ,]+(.+)""" }) { it.groupValues[1] }
    return choices.singleOrNull { it.id == current }?.let { Route(it,text,false) }
}

/** Only the user's own words can authorize a new app. Resolve every explicit hop before acting. */
fun itinerary(phrase: String, apps: List<TargetApp>, foreground: String?): List<Route> {
    require(phrase.isNotBlank() && phrase.length<=500) { "Give a shorter instruction" }
    val split=Regex("""(?i)(?:\s*,?\s+(?:and then|then|and)\s+|[.;,]\s+)(?=(?:open|launch|switch to|go into|go to|use|in)\s+)""")
    val pieces=phrase.trim().split(split)
    require(pieces.size in 1..5) { "Use up to five apps per command" }
    return pieces.mapIndexed { index, part ->
        val resolved=route(part,apps,foreground.takeIf { index==0 }) ?: error("Name a supported app for “"+Safety.redact(part).take(32)+"”")
        check(resolved.command.isNotBlank() && (index==0 || resolved.launch)) { "Name the next app" }
        resolved
    }
}

/** The destination must be explicit. Only a locally verified integer can cross the boundary. */
fun Route.withAnswer(previous: String?): Route {
    val ref=Regex("""(?i)\b(?:the |that )?(?:previous |last )?(?:result|answer)\b""")
    if(previous==null || !Regex("""-?\d{1,6}""").matches(previous)) return this
    return copy(command=command.replace(ref,previous))
}

private val digits = listOf("zero","one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve")
internal fun calculatorKey(label: String): String? = when (val s = label.trim().lowercase()) {
    "×","x","*","multiply","times","multiplication","multiplied by","by" -> "×"
    "plus","+","add" -> "+"
    "subtract","minus","-","−" -> "−"
    "=","equals","equal","calculate" -> "="
    "ac","all clear","clear","c" -> "AC"
    else -> when {
        s.length == 1 && s[0] in '0'..'9' -> s
        s in digits.take(10) -> digits.indexOf(s).toString()
        else -> null
    }
}

/** Small offline fast path. Each key is resolved afresh and only the display can verify the answer. */
class Calculation private constructor(private val keys: String, val answer: String) : Planner {
    private var clear = false
    companion object {
        fun parse(pkg: String, command: String): Calculation? {
            if (!pkg.contains("calculator",true)) return null
            val input = command.lowercase().trim().removePrefix("calculate ").removePrefix("multiply ")
                .removePrefix("what is ").trimEnd('?','.')
            val match = Regex("""([a-z]+|\d{1,3})\s*(times|multiplied by|by|plus|minus|[+×x*−-])\s*([a-z]+|\d{1,3})""")
                .matchEntire(input) ?: return null
            fun number(s: String) = s.toIntOrNull() ?: digits.indexOf(s).takeIf { it >= 0 }
            val a = number(match.groupValues[1]) ?: return null
            val b = number(match.groupValues[3]) ?: return null
            val key = calculatorKey(match.groupValues[2]) ?: return null
            val result = when(key) { "×" -> a*b; "+" -> a+b; "−" -> a-b; else -> return null }
            return Calculation("$a$key$b=",result.toString())
        }
    }
    private fun key(screen: Screen,symbol: String) =
        screen.nodes.singleOrNull { it.tap && calculatorKey(it.name) == symbol }
    private fun symbol(screen: Screen,past: List<Outcome>):String? {
        if(past.isEmpty() && key(screen,"AC")!=null && screen.nodes.any {
                !it.tap && (it.name+it.value).any(Char::isDigit) && it.name != "0"
            }) return "AC"
        val cleared=past.firstOrNull()?.let { first ->
            first.step.id==key(first.after,"AC")?.id
        }==true
        return keys.getOrNull(past.size - if(cleared) 1 else 0)?.toString()
    }
    fun hint(screen: Screen,past: List<Outcome>)=symbol(screen,past)?.let { key(screen,it)?.id }
    override suspend fun next(objective: String, screen: Screen, past: List<Outcome>): Step {
        symbol(screen,past)?.let { symbol ->
            return Step(Verb.tap,key(screen,symbol)?.id ?: error("Can't identify the $symbol key"))
        }
        return Step(Verb.finish, evidence=displayed(screen) ?: error("Can’t verify the calculator display"))
    }
    fun displayed(screen: Screen): String? = screen.nodes.filter { !it.tap || it.edit || it.resource.contains("result",true) }
            .flatMap { listOf(it.name,it.value) }.firstOrNull {
                it.replace("−","-").replace(",","").trim() == answer
            }
}
