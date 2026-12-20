----------------------------- MODULE Interbank -----------------------------
EXTENDS TLC
CONSTANT FailOnUnknown
VARIABLES bank, db, phase
vars == <<bank, db, phase>>

\* One committed payment. The bank result is independent of response delivery.
Init == /\ bank = "undecided" /\ db = "PENDING" /\ phase = "sent"
BankDecides == /\ phase = "sent"
               /\ bank' \in {"SUCCESS","FAILED"}
               /\ phase' = "waiting"
               /\ UNCHANGED db
Reply == /\ phase = "waiting" /\ db' = bank
         /\ phase' = "done" /\ UNCHANGED bank
Timeout == /\ phase = "waiting" /\ phase' = "inquiry"
           /\ UNCHANGED <<bank,db>>
Confirmed == /\ phase = "inquiry" /\ db' = bank
             /\ phase' = "done" /\ UNCHANGED bank
\* All immediate inquiry attempts have timed out.
Exhausted == /\ phase = "inquiry"
             /\ db' = IF FailOnUnknown THEN "FAILED" ELSE "PENDING"
             /\ phase' = "afterTimeout" /\ UNCHANGED bank
NightlyJob == /\ phase = "afterTimeout" /\ db = "PENDING"
              /\ db' = bank /\ phase' = "done" /\ UNCHANGED bank
Next == BankDecides \/ Reply \/ Timeout \/ Confirmed \/ Exhausted \/ NightlyJob
Spec == Init /\ [][Next]_vars
NoFalseFailure == bank = "SUCCESS" => db # "FAILED"
=============================================================================
