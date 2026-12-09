package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test

class CurlSpeechPolicyTest {
    private fun result(id:Int,movement:Boolean=false)=CurlFormResult(id,CurlFormProfile(),
        CurlIssueResult(if(movement) CurlIssueState.NOT_OBSERVED else CurlIssueState.PRESENT,"agreement"),
        CurlIssueResult(if(movement) CurlIssueState.PRESENT else CurlIssueState.NOT_OBSERVED,"agreement"))
    private fun next(p:CurlSpeechPolicy,id:Int,time:Long,movement:Boolean=false,issue:String?=null,age:Long=0)=
        p.next("test",id,issue,result(id,movement),time,time-age,time)

    @Test fun sameCorrectionIsOncePerRepWithEightSecondCooldownAndNewInstructionMayFollow() {
        val p=CurlSpeechPolicy()
        assertNotNull(next(p,1,1000));assertNull(next(p,1,1001))
        assertNull(next(p,2,8999));assertNotNull(next(p,3,9000))
        assertEquals("Keep your upper arm steady by your side.",next(p,4,9100,true)!!.text)
        assertNull(next(p,3,10000))
    }
    @Test fun staleFutureAndPoorTrackingAssessmentsNeverSpeak() {
        val p=CurlSpeechPolicy()
        assertNull(next(p,1,10000,age=6001));assertNull(next(p,2,11000,age=-1))
        assertNull(next(p,3,12000,issue="selected_arm_not_visible"))
        assertNull(next(p,3,12001)) // Consumed while tracking was poor, never replayed later.
        assertNotNull(next(p,4,13000,age=6000))
    }
    @Test fun targetHasPriorityOnceAndNoFormCueCanFollowIt() {
        val p=CurlSpeechPolicy()
        assertNull(next(p,8,10000,issue="tracking_lost"))
        assertEquals(CurlVoiceCueKind.TARGET_REACHED,next(p,8,10100)!!.kind)
        assertNull(next(p,8,11000));assertNull(next(p,9,20000))
    }
    @Test fun sessionChangeNeedsAnExplicitNewPolicyAndUnknownCannotSpeak() {
        val p=CurlSpeechPolicy()
        assertNotNull(next(p,1,1000))
        assertNull(p.next("another",2,null,result(2),10000,10000,10000))
        assertNotNull(CurlSpeechPolicy().next("another",1,null,result(1),10000,10000,10000))
        val unknown=CurlIssueResult(CurlIssueState.UNKNOWN,"disagreement")
        assertNull(p.next("test",2,null,result(2).copy(incompleteExtension=unknown,elbowMovement=unknown),10000,10000,10000))
    }
}
