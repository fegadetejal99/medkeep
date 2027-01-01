package com.medkeep.app.domain

import org.junit.Test
import com.medkeep.app.model.*

class CatalogTest {
    @Test fun variants() {
        val index=CatalogMatch.Index(listOf("Example","Acetaminophen"),"120 mg/5mL oral")
        check(index.rank(CatalogMatch.key("PARACETAMOL"))==0)
        check(index.rank(CatalogMatch.key("example 120mg/5 ml"))!=null)
        check(index.rank(CatalogMatch.key("example 125mg/5 ml"))==null)
    }
    @Test fun spelling() {
        val index=CatalogMatch.Index(listOf("metformin"),"")
        check(index.rank("metformn")==3)
        check(index.rank("metf")==1)
        check(index.rank("metformin")==0)
    }
    @Test fun formUnits() {
        check("mL" in CatalogMatch.units("SUSPENSION","ORAL"))
        check("tablets" in CatalogMatch.units("TABLET, FILM COATED","ORAL"))
        check(CatalogMatch.units("","ORAL").isEmpty())
    }
    @Test fun prescriptionIsolation() {
        val m=Medicine(memberId=1,name="Sample",sourcePrescriptionId=9)
        val p=Prescription(id=9,memberId=2,doctorName="QA",dateIso="2026-09-01",notes="fever")
        fun result(rx:Prescription)=MedicineHistory.matches(m,FamilyMember(id=1,name="QA"),"fever",rx,emptyList(),"","")
        check(!result(p))
        check(!result(p.copy(memberId=1,id=3)))
        check(result(p.copy(memberId=1)))
    }
}
