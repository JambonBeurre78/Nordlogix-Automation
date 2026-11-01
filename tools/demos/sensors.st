(* LESSON 12 - block SENSORS
   Six sensors on the ME network, each one an input bit of the PLC (the channel of the sensor is the bit):
     Ind_Det    I0.0  inductive: metal only (an iron block, an iron ingot on the ground, a minecart)
     Cap_Det    I0.1  capacitive: any block, item or creature
     Photo_Det  I0.2  photoelectric beam, 3 blocks: someone or something crosses it
     Hall_Det   I0.3  Hall: a magnet in front of it
     Limit_Det  I0.4  limit switch: something touches it
     Level_High I0.5  level sensor, high switch at 60 %
   The level sensor also gives the analog word %IW5: the level of the cauldron in percent (0..100).
   The six lamps copy the six bits. The photoelectric beam is counted: Beam_Count (%MW1), HMI_Reset clears it. *)
VAR
  cnt : CTU;        (* counts the rising edges of the beam bit *)
END_VAR

"Lamp_Ind" := "Ind_Det";
"Lamp_Cap" := "Cap_Det";
"Lamp_Photo" := "Photo_Det";
"Lamp_Hall" := "Hall_Det";
"Lamp_Limit" := "Limit_Det";
"Lamp_Level" := "Level_High";

(* the level sensor delivers percent already: no scaling needed *)
"Level_Pct" := "Level_Raw";

cnt(CU := "Photo_Det", R := "HMI_Reset", PV := 999);
"Beam_Count" := INT_TO_REAL(cnt.CV);
