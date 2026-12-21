import { useState } from 'react';
import { motion } from 'framer-motion';

/**
 * Interactive 3D Perspective Tilt Card with dynamic radial specular spotlight
 * and smooth 2D Framer Motion entrance physics.
 */
export default function TiltCard3D({ children, className = '', delay = 0 }) {
  const [tilt, setTilt] = useState({ rx: 0, ry: 0, gx: 50, gy: 50, active: false });

  const handleMouseMove = (e) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const x = e.clientX - rect.left;
    const y = e.clientY - rect.top;
    const px = x / rect.width;
    const py = y / rect.height;
    setTilt({
      rx: (0.5 - py) * 10,
      ry: (px - 0.5) * 12,
      gx: px * 100,
      gy: py * 100,
      active: true,
    });
  };

  const handleMouseLeave = () => {
    setTilt({ rx: 0, ry: 0, gx: 50, gy: 50, active: false });
  };

  return (
    <motion.div
      initial={{ opacity: 0, y: 18, scale: 0.97 }}
      animate={{ opacity: 1, y: 0, scale: 1 }}
      transition={{ duration: 0.42, delay, ease: [0.22, 1, 0.36, 1] }}
      style={{ perspective: 1000 }}
      className="h-full"
    >
      <div
        onMouseMove={handleMouseMove}
        onMouseLeave={handleMouseLeave}
        style={{
          transform: `rotateX(${tilt.rx}deg) rotateY(${tilt.ry}deg) translateZ(${tilt.active ? '6px' : '0px'})`,
          transition: tilt.active ? 'transform 80ms ease-out' : 'transform 420ms cubic-bezier(0.22,1,0.36,1)',
          transformStyle: 'preserve-3d',
        }}
        className={`relative h-full overflow-hidden ${className}`}
      >
        <div
          className="pointer-events-none absolute inset-0 transition-opacity duration-300"
          style={{
            opacity: tilt.active ? 1 : 0,
            background: `radial-gradient(280px circle at ${tilt.gx}% ${tilt.gy}%, rgba(56, 189, 248, 0.16), transparent 70%)`,
          }}
        />
        {children}
      </div>
    </motion.div>
  );
}
