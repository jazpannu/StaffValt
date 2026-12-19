package com.pannulabs.staffvalt.data.model

/**
 * The folders documents are organised into, with the standard document types of a government
 * employee's service record and personal file. A document's folder comes from its type, so no
 * extra column is stored and documents saved by older versions still land in a sensible folder.
 */
enum class DocFolder(
    val category: DocumentCategory,
    val title: String,
    val subtitle: String,
    val types: List<String>,
    /** Words that place a free-text or older type in this folder. */
    private val keywords: List<String> = emptyList()
) {
    // Service record, in the order a career builds it.
    APPOINTMENT(
        DocumentCategory.SERVICE, "Appointment & Joining", "First appointment, joining, confirmation",
        listOf(
            "First Appointment Letter",
            "Joining Order",
            "Joining Report / Application",
            "Probation / Confirmation Order",
            "Medical Fitness Certificate",
            "Police / Character Verification",
            "Oath / Declaration"
        ),
        listOf("appoint", "joining", "offer letter", "confirmation", "probation", "employment contract")
    ),
    TRANSFER(
        DocumentCategory.SERVICE, "Transfers & Postings", "Transfer, relieving, joining at new post",
        listOf(
            "Transfer Order",
            "Relieving Order",
            "Joining Report (after Transfer)",
            "Deputation Order",
            "Charge Handover / Takeover"
        ),
        listOf("transfer", "relieving", "posting", "deputation", "charge")
    ),
    PROMOTION(
        DocumentCategory.SERVICE, "Promotions", "Promotion orders and pay fixation",
        listOf(
            "Promotion Order",
            "Joining after Promotion",
            "Pay Fixation on Promotion",
            "DPC Proceedings"
        ),
        listOf("promot", "dpc")
    ),
    MACP(
        DocumentCategory.SERVICE, "MACP / ACP", "Financial upgradations",
        listOf(
            "MACP Order",
            "ACP / Time-Scale Order",
            "Pay Fixation on MACP"
        ),
        listOf("macp", "acp", "time-scale", "time scale", "upgradation")
    ),
    PAY(
        DocumentCategory.SERVICE, "Pay & Increments", "Increments, pay fixation, salary",
        listOf(
            "Annual Increment Order",
            "Pay Fixation / Pay Commission",
            "Salary Slip",
            "Last Pay Certificate (LPC)",
            "Arrears Order"
        ),
        listOf("increment", "salary", "pay ", "pay slip", "payslip", "fixation", "arrear", "lpc", "appraisal")
    ),
    LEAVE(
        DocumentCategory.SERVICE, "Leave & Training", "Leave sanctions, courses, exams",
        listOf(
            "Leave Sanction Order",
            "Leave Encashment",
            "Training Certificate",
            "Departmental Exam Result"
        ),
        listOf("leave", "training", "course", "exam", "certification")
    ),
    RECORDS(
        DocumentCategory.SERVICE, "Service Book & APAR", "Service book, APAR, GPF / NPS",
        listOf(
            "Service Book Pages",
            "APAR / ACR",
            "GPF / NPS Statement",
            "Nomination Form",
            "Group Insurance (GIS)"
        ),
        listOf("service book", "apar", "acr", "gpf", "nps", "pran", "nomination", " gis")
    ),
    OTHER_SERVICE(
        DocumentCategory.SERVICE, "Other Service Records", "NOC, disciplinary, retirement",
        listOf(
            "NOC",
            "Show-cause / Disciplinary",
            "Retirement / Pension Papers",
            "Employee ID Card",
            "Other Service Document"
        )
    ),

    // Personal file.
    IDENTITY(
        DocumentCategory.PERSONAL, "Identity", "Aadhaar, PAN, passport, licence",
        listOf(
            "Aadhaar Card",
            "PAN Card",
            "Voter ID",
            "Passport",
            "Driving Licence"
        ),
        listOf("aadhaar", " pan", "passport", "voter", "driv", "national id", "ssn")
    ),
    EDUCATION(
        DocumentCategory.PERSONAL, "Education", "Certificates, degrees, marksheets",
        listOf(
            "10th Certificate",
            "12th Certificate",
            "Graduation Degree",
            "Post Graduation Degree",
            "Marksheet",
            "Professional / Technical Certificate"
        ),
        listOf("10th", "12th", "degree", "diploma", "marksheet", "transcript", "education")
    ),
    CERTIFICATES(
        DocumentCategory.PERSONAL, "Certificates", "Birth, caste, domicile, marriage",
        listOf(
            "Birth Certificate",
            "Caste Certificate",
            "Domicile / Residence Certificate",
            "Income Certificate",
            "Marriage Certificate",
            "Disability Certificate"
        ),
        listOf("birth", "caste", "domicile", "residence", "income", "marriage", "disability", "address proof")
    ),
    FINANCE(
        DocumentCategory.PERSONAL, "Bank & Finance", "Bank, tax, insurance",
        listOf(
            "Bank Passbook / Cheque",
            "Income Tax Return (ITR)",
            "Form 16",
            "Insurance Policy",
            "Investment Record"
        ),
        listOf("bank", "cheque", "tax", "itr", "form 16", "insurance", "investment")
    ),
    HEALTH(
        DocumentCategory.PERSONAL, "Health & Family", "Medical, health card, family",
        listOf(
            "Medical Record",
            "Health Card (CGHS / State)",
            "Family Member ID",
            "Photo & Signature"
        ),
        listOf("medical", "health", "family", "photo", "signature")
    ),
    OTHER_PERSONAL(
        DocumentCategory.PERSONAL, "Other Personal", "Anything else",
        listOf("Other Personal Document")
    );

    fun matches(docType: String): Boolean {
        val type = " ${docType.lowercase()} "
        return keywords.any { type.contains(it) }
    }

    companion object {
        fun of(category: DocumentCategory): List<DocFolder> = entries.filter { it.category == category }

        /** The folder a document belongs in, from its category and type. */
        fun forDocument(category: String, docType: String): DocFolder {
            val cat = if (category == DocumentCategory.PERSONAL.name) DocumentCategory.PERSONAL else DocumentCategory.SERVICE
            val folders = of(cat)
            folders.firstOrNull { f -> f.types.any { it.equals(docType.trim(), ignoreCase = true) } }?.let { return it }
            folders.firstOrNull { it.matches(docType) }?.let { return it }
            return if (cat == DocumentCategory.PERSONAL) OTHER_PERSONAL else OTHER_SERVICE
        }

        fun forDocument(doc: DocumentEntity): DocFolder = forDocument(doc.category, doc.docType)

        /** Types that usually carry an expiry date, so the add form offers one. */
        val typesWithExpiry = setOf(
            "Passport",
            "Driving Licence",
            "Insurance Policy",
            "Health Card (CGHS / State)",
            "Income Certificate"
        )
    }
}
