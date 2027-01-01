package com.medkeep.app.domain

import com.medkeep.app.model.*
import java.time.LocalDate
import org.junit.Test

class HistoryTest {
    private val m = Medicine(id=1, memberId=1,name="Example",symptoms="Fever|Acidity",startDateIso="2026-12-02",endDateIso="2026-12-05")
    private val person = FamilyMember(id=1,name="QA")
    private fun matches(q:String, owner:FamilyMember=person, dates:List<String> = listOf("2026-12-04")) =
        MedicineHistory.matches(m,owner,q,null,dates,"","",LocalDate.parse("2027-01-01"))
    @Test fun window() {
        check(m.courseStatus("2026-12-01")=="Upcoming")
        check(m.current("2026-12-02") && m.current("2026-12-05"))
        check(m.courseStatus("2026-12-06")=="Completed")
    }
    @Test fun naturalLanguage() {
        check(matches("What medicine did I take for high temperature?"))
        check(matches("What did I take for heartburn last month?"))
        check(!matches("What did I take for acidity last month?",dates=listOf("2026-11-01")))
    }
    @Test fun isolation() {
        check(!matches("fever",person.copy(id=2)))
        check(!matches("What did I take for fever?",dates=emptyList()))
        check(!matches("Show my child's previous fever medicines"))
    }
    @Test fun forms() { check(MedicineHistory.units.size >= 21 && MedicineHistory.units["Oral suspension"]=="mL") }
}
