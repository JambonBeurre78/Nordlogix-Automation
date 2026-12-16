(* Tutorial: PLC CMD of /mca demo net_demo. Lever 1 starts the machine on another sub-network, by its ADDRESS; lever 2 starts the robot cell two
   tunnels away, by its NAME. The producers export Enable and Go with #shared:rw in the tag comment. _Q is the quality of the link (TRUE = good). *)
VAR
  machine_ok : BOOL;
END_VAR

IP_10_30_1_10.Enable := %I0.0;
CELL.Go := %I0.1;
%Q0.0 := IP_10_30_1_10.Running;
machine_ok := IP_10_30_1_10.Running_Q;
%Q0.1 := machine_ok;
%Q0.2 := CELL.Go_Q;
