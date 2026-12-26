// v2.0 glue: right-hand rig, look-ahead preview, finger-order animator and
// guitar skins, registered as window.FretFlowV2 so bridge.js can forward
// unknown command types without touching the v1 handler surface.
import { RightHandStrum } from './rightHandStrum.js';
import { NextChordPreview } from './nextChordPreview.js';
import { FingerOrderAnimator } from './fingerOrderAnimator.js';
import { GuitarSkins } from './guitarSkins.js';

export function initV2(ctx) {
  const { mats, hand, guitarGroup, emit } = ctx;
  const rightHand = new RightHandStrum(mats);
  guitarGroup.add(rightHand.group);
  rightHand.onString = (stringIndex, velocity) => {
    emit('rightHandString', { stringIndex, velocity });
  };

  const preview = new NextChordPreview();
  guitarGroup.add(preview.group);

  const animator = new FingerOrderAnimator(hand);
  guitarGroup.add(animator.group);
  animator.onStep = (stringIndex, finger) => {
    emit('fingerPlaced', { stringIndex, finger });
  };
  animator.onDone = () => emit('fingerOrderDone', {});

  const skins = new GuitarSkins(mats);

  const handle = (msg) => {
    if (!msg || !msg.type) return;
    switch (msg.type) {
      case 'finish':
        skins.applyFinish(msg.finish || 'sitka');
        emit('finishApplied', { finish: skins.current });
        break;
      case 'rightHand':
        rightHand.perform(msg.gesture || 'down', msg.velocity || 1, msg.duration || 0.34);
        break;
      case 'nextChord':
        if (msg.frets && msg.frets.length === 6) {
          preview.show(msg.frets, msg.fingers || [0, 0, 0, 0, 0, 0], msg.barreFret || 0);
        }
        break;
      case 'clearNext':
        preview.clear();
        break;
      case 'animateOrder':
        animator.animateTo(msg.frets || [], msg.fingers || [], msg.barreFret || 0, msg.speedScale || 1);
        break;
      case 'cancelOrder':
        animator.cancel();
        break;
      default:
        break;
    }
  };

  window.FretFlowV2 = { handle, rightHand, preview, animator, skins };

  return {
    update(dt, t) {
      rightHand.update(dt);
      preview.update(dt);
      animator.update(dt);
    },
  };
}
