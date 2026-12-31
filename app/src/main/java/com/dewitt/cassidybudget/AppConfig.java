package com.dewitt.cassidybudget;

/** Generated Wave 1 app definition (Dec 31, 2026). */
final class AppConfig {
    static final String MODE = "budget";
    static final String TITLE_EN = "Cassidy Budget App";
    static final String TITLE_ES = "Cassidy Presupuesto";
    static final String TAGLINE_EN = "Monthly budget you can edit, redo, and export to PDF or Word — with smart offline help.";
    static final String TAGLINE_ES = "Presupuesto mensual editable que puedes rehacer y exportar a PDF o Word, con ayuda inteligente sin internet.";
    static final String SERVICE_EN = "Cassidy Budget Review — send us your budget and we will review it with you and suggest cuts. Ask for a quote by email.";
    static final String SERVICE_ES = "Revisión de Presupuesto Cassidy: envíanos tu presupuesto y lo revisamos contigo con sugerencias de ahorro. Pide cotización por correo.";
    static final String DISCLAIMER_EN = "Educational budgeting tool only — not financial advice.";
    static final String DISCLAIMER_ES = "Herramienta educativa de presupuesto; no es asesoría financiera.";
    static final String[] TIPS_EN = {"Start with income first, then fixed bills, then flexible spending.", "The 50/30/20 guide in the summary is a starting point, not a rule.", "Give every dollar a job: if money is left over, assign it to savings or debt.", "Redo last month's budget in minutes: open it, change the numbers, export again."};
    static final String[] TIPS_ES = {"Empieza por los ingresos, luego gastos fijos y después gastos flexibles.", "La guía 50/30/20 del resumen es un punto de partida, no una regla.", "Dale un trabajo a cada dólar: si sobra dinero, asígnalo a ahorro o deuda.", "Rehaz el presupuesto del mes pasado en minutos: ábrelo, cambia los números y exporta otra vez."};
    // key, labelEN, labelES, type, sectionEN, sectionES
    static final String[][] FIELDS = {
        {"month", "Month", "Mes", "text", "Budget", "Presupuesto"},
        {"inc_job", "Job income ($)", "Ingreso del trabajo ($)", "number", "Income", "Ingresos"},
        {"inc_other", "Other income ($)", "Otros ingresos ($)", "number", "Income", "Ingresos"},
        {"exp_rent", "Rent / mortgage ($)", "Renta / hipoteca ($)", "number", "Expenses", "Gastos"},
        {"exp_utilities", "Utilities ($)", "Servicios (luz, agua) ($)", "number", "Expenses", "Gastos"},
        {"exp_food", "Food / groceries ($)", "Comida / supermercado ($)", "number", "Expenses", "Gastos"},
        {"exp_transport", "Transport / gas ($)", "Transporte / gasolina ($)", "number", "Expenses", "Gastos"},
        {"exp_insurance", "Insurance ($)", "Seguros ($)", "number", "Expenses", "Gastos"},
        {"exp_debt", "Debt payments ($)", "Pagos de deuda ($)", "number", "Expenses", "Gastos"},
        {"exp_fun", "Fun / eating out ($)", "Diversión / comer fuera ($)", "number", "Expenses", "Gastos"},
        {"exp_other", "Other expenses ($)", "Otros gastos ($)", "number", "Expenses", "Gastos"},
        {"goal", "Savings goal", "Meta de ahorro", "text", "Goals & notes", "Metas y notas"},
        {"notes", "Notes", "Notas", "multi", "Goals & notes", "Metas y notas"}
    };
}
