import { useEffect, useRef } from 'react';
import * as THREE from 'three';

/**
 * Interactive WebGL 3D Core + Orbital Data Rings + Particle Constellation.
 * Adapts smoothly to mouse movement and works both as a full-screen Login backdrop
 * and as a compact 3D holographic telemetry widget on the Dashboard.
 */
export default function Scene3DBackground({
  variant = 'hero', // 'full' | 'hero'
  dark = true,
  className = '',
}) {
  const containerRef = useRef(null);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    let renderer;
    let animationId;
    try {
      renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
    } catch {
      return; // Graceful fallback if WebGL unavailable
    }

    const width = container.clientWidth || 400;
    const height = container.clientHeight || 300;
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    container.innerHTML = '';
    container.appendChild(renderer.domElement);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(45, width / height, 0.1, 100);
    camera.position.z = variant === 'full' ? 7.5 : 5.4;

    const group = new THREE.Group();
    scene.add(group);

    // Outer geometric wireframe icosahedron
    const icoGeo = new THREE.IcosahedronGeometry(variant === 'full' ? 1.85 : 1.55, 1);
    const icoMat = new THREE.MeshBasicMaterial({
      color: dark ? 0x38bdf8 : 0x2563eb,
      wireframe: true,
      transparent: true,
      opacity: dark ? 0.52 : 0.42,
    });
    const icosahedron = new THREE.Mesh(icoGeo, icoMat);
    group.add(icosahedron);

    // Inner glowing octahedron core
    const innerGeo = new THREE.OctahedronGeometry(variant === 'full' ? 0.95 : 0.8, 0);
    const innerMat = new THREE.MeshBasicMaterial({
      color: dark ? 0xa855f7 : 0x6366f1,
      wireframe: true,
      transparent: true,
      opacity: dark ? 0.7 : 0.55,
    });
    const innerCore = new THREE.Mesh(innerGeo, innerMat);
    group.add(innerCore);

    // Orbital telemetry rings
    const ring1Geo = new THREE.TorusGeometry(variant === 'full' ? 2.65 : 2.15, 0.018, 16, 96);
    const ring1Mat = new THREE.MeshBasicMaterial({
      color: dark ? 0x22d3ee : 0x0284c7,
      transparent: true,
      opacity: 0.48,
    });
    const ring1 = new THREE.Mesh(ring1Geo, ring1Mat);
    ring1.rotation.x = Math.PI / 3;
    ring1.rotation.y = Math.PI / 6;
    group.add(ring1);

    const ring2Geo = new THREE.TorusGeometry(variant === 'full' ? 3.15 : 2.55, 0.014, 16, 96);
    const ring2Mat = new THREE.MeshBasicMaterial({
      color: dark ? 0x818cf8 : 0x4f46e5,
      transparent: true,
      opacity: 0.35,
    });
    const ring2 = new THREE.Mesh(ring2Geo, ring2Mat);
    ring2.rotation.x = -Math.PI / 2.6;
    ring2.rotation.z = Math.PI / 4;
    group.add(ring2);

    // 3D Particle starfield
    const particleCount = variant === 'full' ? 520 : 280;
    const positions = new Float32Array(particleCount * 3);
    for (let i = 0; i < particleCount; i++) {
      const r = 2.4 + Math.random() * (variant === 'full' ? 7 : 4.2);
      const theta = Math.random() * Math.PI * 2;
      const phi = Math.acos(2 * Math.random() - 1);
      positions[i * 3] = r * Math.sin(phi) * Math.cos(theta);
      positions[i * 3 + 1] = r * Math.sin(phi) * Math.sin(theta);
      positions[i * 3 + 2] = r * Math.cos(phi);
    }
    const particleGeo = new THREE.BufferGeometry();
    particleGeo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
    const particleMat = new THREE.PointsMaterial({
      color: dark ? 0x67e8f9 : 0x3b82f6,
      size: variant === 'full' ? 0.045 : 0.05,
      transparent: true,
      opacity: dark ? 0.78 : 0.55,
    });
    const particles = new THREE.Points(particleGeo, particleMat);
    scene.add(particles);

    const pointer = { x: 0, y: 0, targetX: 0, targetY: 0 };
    const handleMove = (e) => {
      const rect = container.getBoundingClientRect();
      const nx = ((e.clientX - rect.left) / Math.max(rect.width, 1)) * 2 - 1;
      const ny = -(((e.clientY - rect.top) / Math.max(rect.height, 1)) * 2 - 1);
      pointer.targetX = nx * 0.45;
      pointer.targetY = ny * 0.35;
    };
    window.addEventListener('pointermove', handleMove, { passive: true });

    const resizeObserver = new ResizeObserver(() => {
      if (!container) return;
      const w = container.clientWidth || 400;
      const h = container.clientHeight || 300;
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    });
    resizeObserver.observe(container);

    const clock = new THREE.Clock();
    const animate = () => {
      animationId = requestAnimationFrame(animate);
      const t = clock.getElapsedTime();

      pointer.x += (pointer.targetX - pointer.x) * 0.05;
      pointer.y += (pointer.targetY - pointer.y) * 0.05;

      icosahedron.rotation.y = t * 0.28 + pointer.x;
      icosahedron.rotation.x = t * 0.16 + pointer.y;

      innerCore.rotation.y = -t * 0.55;
      innerCore.rotation.z = t * 0.32;

      ring1.rotation.z = t * 0.38;
      ring2.rotation.z = -t * 0.25;

      group.position.y = Math.sin(t * 1.1) * 0.12;
      group.rotation.y = pointer.x * 0.5;
      group.rotation.x = -pointer.y * 0.4;

      particles.rotation.y = t * 0.04 + pointer.x * 0.2;
      particles.rotation.x = pointer.y * 0.15;

      renderer.render(scene, camera);
    };
    animate();

    return () => {
      cancelAnimationFrame(animationId);
      window.removeEventListener('pointermove', handleMove);
      resizeObserver.disconnect();
      icoGeo.dispose();
      icoMat.dispose();
      innerGeo.dispose();
      innerMat.dispose();
      ring1Geo.dispose();
      ring1Mat.dispose();
      ring2Geo.dispose();
      ring2Mat.dispose();
      particleGeo.dispose();
      particleMat.dispose();
      renderer.dispose();
    };
  }, [variant, dark]);

  return <div ref={containerRef} className={`pointer-events-none ${className}`} />;
}
