package ir.amirspel.hey

import android.net.Uri

object Invite {
    private val id=Regex("[0-9a-f]{48}")
    private val shared=Regex("""https://amirspel[.]ir/hey/?(?:[?]join=|#)([0-9a-f]{48})(?![a-zA-Z0-9])""")
    fun url(room:String)=BASE+"?join="+room
    fun fromText(value:CharSequence?):String?=shared.find(value?:"")?.groupValues?.get(1)
    fun parse(uri:Uri?):String?{
        if(uri==null||!uri.isHierarchical)return null
        val candidate=when{
            uri.scheme=="https"&&uri.authority=="amirspel.ir"&&uri.path in listOf("/hey/","/hey") ->
                uri.getQueryParameter("join")?:uri.fragment
            uri.scheme=="heyvoice"&&uri.authority=="join" -> uri.path?.removePrefix("/")
            else -> null
        }
        return candidate?.takeIf{id.matches(it)}
    }
}
