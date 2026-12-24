import { memo, useRef, useState } from 'react';
import Navbar from "../../Components/Navbar";
import axiosInstance from "../../Api/axiosInstance"
import background from "../../Images/SubmitBg.png";
import { useNavigate } from "react-router-dom";
import toast, { Toaster } from "react-hot-toast";
import { Info } from 'lucide-react';

const SubmitProject = () => {
    const studentId = JSON.parse(localStorage.getItem("studentId"))
    const student =JSON.parse(localStorage.getItem("student"))
    const[project,SetProject] = useState({projectName:"",choice:"",tech1:"",tech2:"",tech3:"",description:"",githubUrl:"",liveUrl:""})
    const[groupProject,setGroupProject]= useState({project_name:"",studentList:[],choice:"",tech1:"",tech2:"",tech3:"",description:"",githubUrl:"",liveUrl:""})
    const [errors, setErrors] = useState({});
    const [groupErrors, setGroupErrors] = useState({});
    const [memberId,setMemberId] = useState("");
    const [submitting, setSubmitting] = useState(null);
    const [submitted, setSubmitted] = useState(null);
    const busy = useRef(false);
    const attempts = useRef({});
    const navigate = useNavigate();
    const capitalizeWords = (str) => str.replace(/\b\w/g, char => char.toUpperCase());

    const handleChange = (e) => {
        SetProject(prev =>({...prev,[e.target.name]:e.target.value}))
    }

    const handleGroupChange = (e) => {
        setGroupProject(prev => ({...prev,[e.target.name]:e.target.value}))
    }

    const addMember = async () => {
        const cleanId = memberId.trim();
        if (!cleanId || isNaN(cleanId)) {
            setGroupErrors({ member: "Enter valid Student ID" });
            return;
        }
        if (!/^\d{10}$/.test(cleanId)) {
            setGroupErrors({member: "Student ID must contain exactly 10 digits" });
            return;
        }
        if (parseInt(cleanId) === parseInt(studentId)) {
            setGroupErrors({ member: "You cannot add yourself as a team member"});
            return;
        }
        try {
            const res = await axiosInstance.get( `/student/exists/${cleanId}` );
            if (!res.data) {
                setGroupErrors({ member: "The student must be registered at the KL Innovation Hub."});
                return;
            }
            const exists = groupProject.studentList.some( s => s.studentId === parseInt(cleanId));
            if (exists) {setGroupErrors({member: "Student already added"});
                return;
            }
            setGroupProject(prev => ({...prev, studentList: [...prev.studentList, { studentId: parseInt(cleanId) }]}));
            setGroupErrors({});
            setMemberId("");
        } catch {
            setGroupErrors({
                member: "Unable to verify student."
            });
        }
    };

    const removeMember = (id) => {
        setGroupProject(prev => ({...prev,studentList: prev.studentList.filter( s => s.studentId !== id)}));
    }   
    
    const submit = async (type) => {
        const group = type === "group";
        if (busy.current || !(group ? validateGroupProject() : validateProject())) return;

        // Both forms share the same cooldown. Lock synchronously, including the redirect delay.
        busy.current = true;
        setSubmitting(type);
        try {
            const payload = group
                ? { ...groupProject, project_name: capitalizeWords(groupProject.project_name.trim()) }
                : { ...project, projectName: capitalizeWords(project.projectName.trim()) };
            const snapshot = JSON.stringify(payload);
            // Reuse a key if a response was lost. Edited submissions get a new key.
            if (attempts.current[type]?.snapshot !== snapshot) {
                attempts.current[type] = { snapshot, key: window.crypto?.randomUUID?.() };
            }
            const path = group ? `/groupProject/submit/${studentId}` : "/project/submit";
            const response = await axiosInstance.post(path, {
                ...payload, submissionKey: attempts.current[type].key,
            });
            const success = group ? "Group Project Submitted Sucessfully" : "Project Submitted Sucessfully";
            if (response.data !== success) throw new Error("Unable to confirm submission. Please try again.");
        } catch (error) {
            busy.current = false;
            setSubmitting(null);
            const data = error.response?.data;
            const message = data?.message || (typeof data === "string" && data)
                || error.message || "Unable to submit your project.";
            const showErrors = group ? setGroupErrors : setErrors;
            showErrors({ submit: message });
            toast.error(message);
            return;
        }

        setSubmitting(null);
        setSubmitted(type);
        toast.success("Project Submitted For Review");
        setTimeout(() => navigate("/dashboard"), 1500);
        window.gtag?.("event", "project_submit", { project_type: type });
    };

    const validateProject = () => {
        let newErrors = {};
        if (!project.projectName.trim()) {
            newErrors.projectName = "Project title is required";
        }
        if (!project.choice) {
            newErrors.choice = "Please select a project category";
        }

        if (!project.tech1.trim() && !project.tech2.trim() && !project.tech3.trim()) {
            newErrors.tech = "At least one technology is required";
        }
    
        if (!project.description.trim()) {
            newErrors.description = "Description is required";
        } else if (project.description.length < 50) {
            newErrors.description ="Description must be at least 50 characters";
        }else if (project.description.length > 500) {
            newErrors.description ="Description cannot exceed 500 characters";
        }
        if (!project.githubUrl.trim()) {
            newErrors.githubUrl = "GitHub URL is required";
        } else if (!/^https?:\/\/(www\.)?github\.com\/.+$/i.test(project.githubUrl)) {
            newErrors.githubUrl = "Enter a valid GitHub repository URL";
        }
        setErrors(newErrors);
        return Object.keys(newErrors).length === 0;
    };
    const validateGroupProject = () => {
    let newErrors = {};

    if (!groupProject.project_name.trim()) {
        newErrors.projectName = "Project title is required";
    }
    if (!groupProject.choice) {
        newErrors.choice = "Please select a project category";
    }
    if (!groupProject.tech1.trim() &&!groupProject.tech2.trim() &&!groupProject.tech3.trim()) {
        newErrors.tech = "At least one technology is required";
    }

    if (!groupProject.description.trim()) {
        newErrors.description = "Description is required";
    } else if (groupProject.description.length < 50) {
        newErrors.description = "Description must be at least 50 characters";
    }else if (groupProject.description.length > 500) {
            newErrors.description ="Description cannot exceed 500 characters";
    }

    if (!groupProject.githubUrl.trim()) {
        newErrors.githubUrl = "GitHub URL is required";
    } else if (!/^https?:\/\/(www\.)?github\.com\/.+$/i.test(groupProject.githubUrl)) {
        newErrors.githubUrl = "Enter a valid GitHub repository URL";
    }

    if (groupProject.studentList.length === 0) {
        newErrors.member = "Add at least one team member";
    }
    setGroupErrors(newErrors);
    return Object.keys(newErrors).length === 0;
};

  return (
    <div className="min-h-screen bg-linear-to-b from-primary via-secondary to-oxford-blue">
        <Navbar/>

        <div className="flex flex-col-reverse lg:flex-row  lg:pl-10 gap-5 items-center bg-submitProject text-vanilla-custard">           
            <div className="w-full lg:w-1/2 flex flex-col gap-3 text-center lg:text-left py-6">
                <h1 className =" text-3xl font-bold">Unleash Your Potential at the Hub!</h1>
                <p className="font-serif">Join today to give life to your projects and share your innovation with peers.</p>
            </div>
            <div className="w-full lg:w-1/2 flex justify-center lg:justify-end items-end">
                <img src={background} className="h-40 sm:h-48 lg:h-50 w-auto"/>
            </div>
        </div>
        <h1 className="text-2xl sm:text-3xl font-bold text-center py-5 text-vanilla-custard">Solo Project Submission</h1>
        <div className="flex flex-col lg:flex-row w-full pb-15 px-4 lg:px-5 gap-5">
            <div className="w-full lg:w-1/5 flex flex-col gap-4 p-5 bg-vanilla-custard border border-tan rounded-2xl shadow-lg">
                <h2 className="font-semibold text-lg text-secondary border-b border-tan pb-2">Student Info</h2>
                <div className="flex justify-center">
                <img src={ student.avatarUrl ||`/avatars/Avatar${(student.studentId % 40) + 1}.webp` }
                    alt={student.student_name}
                    className="w-24 h-24 rounded-full object-cover border-4 border-light-blue shadow-md"
                />
                </div>
                <div className="flex flex-col gap-2 p-2">
                    <div className="rounded-lg p-2 bg-light-blue text-dark-navy">{student.student_name}</div>
                    <div className="rounded-lg p-2 bg-light-blue text-dark-navy">{studentId}</div>
                    <div className="rounded-lg p-2 bg-light-blue text-dark-navy">{student.year}</div>
                    <div className="rounded-lg p-2 bg-light-blue text-dark-navy">{student.branch}</div>
                </div>
            </div>

            <div className="w-full lg:w-1/2 flex flex-col gap-4 p-5 bg-vanilla-custard border border-tan rounded-2xl shadow-lg transition-all duration-300 hover:shadow-2xl hover:-translate-y-1">
                <h2 className="font-semibold text-lg text-secondary border-b border-tan pb-2">Project Information</h2>
                <input onChange={handleChange} name="projectName" value={project.projectName} type="text" placeholder="Project Title *" className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                {errors.projectName && (
                    <p className="text-red-500 text-sm">
                        {errors.projectName}
                    </p>
                )}
                <select name="choice" value={project.choice} onChange={handleChange} className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none">
                    <option value="">Select Project Category *</option>
                    <option>AI/ML</option>
                    <option>Data Science</option>
                    <option>Web Development</option>
                    <option>Mobile App Development</option>
                    <option>Cloud Computing</option>
                    <option>Cybersecurity</option>
                    <option>Internet of Things (IoT)</option>
                    <option>Robotics</option>
                    <option>Embedded Systems</option>
                    <option>Blockchain</option>
                    <option>Computer Vision</option>
                    <option>Natural Language Processing (NLP)</option>
                    <option>DevOps</option>
                    <option>AR/VR</option>
                    <option>Other</option>
                </select>
                {errors.choice && (
                    <p className="text-red-500 text-sm">
                        {errors.choice}
                    </p>
                )}
                <div className="flex flex-col sm:flex-row gap-2">
                    <input onChange={handleChange} name="tech1" value={project.tech1} type="text" placeholder="Technology (e.g.React) *"  className="flex-1 min-w-0 p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                    <input onChange={handleChange} name="tech2" value={project.tech2} type="text" placeholder="Technology (e.g.Arduino)"  className="flex-1 min-w-0 p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                    <input onChange={handleChange} name="tech3" value={project.tech3} type="text" placeholder="Language (e.g.Python)"  className="flex-1 min-w-0 p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                </div>
                {errors.tech && (
                    <p className="text-red-500 text-sm">
                        {errors.tech}
                    </p>
                )}
                <textarea onChange={handleChange} maxLength={500} name="description" value={project.description} 
                          placeholder="Detailed Description *" className="p-3 border border-misty-sage rounded-lg h-28 bg-white focus:border-accent focus:outline-none"> 
                </textarea>
                <div className="flex justify-between items-center">
                    {errors.description && (
                        <p className="text-red-500 text-sm">
                            {errors.description}
                        </p>
                    )}                    
                    <p className="text-sm text-gray-500 text-right">
                        {project.description.length}/500
                    </p>
                </div>
            </div>

            <div className="w-full lg:w-1/2 flex flex-col gap-4 p-5 bg-vanilla-custard border border-tan rounded-2xl shadow-lg">
                <div className="flex items-center gap-2 border-b border-tan pb-2">
                    <h2 className="font-semibold text-lg text-secondary">
                        Links & Assets
                    </h2>
                    <div className="relative group">
                        <Info size={18} className="text-accent cursor-help"/>
                        <div className="absolute left-1/2 -translate-x-1/2 top-7 hidden group-hover:block w-64 z-50 bg-secondary text-white text-xsrounded-lg px-3 py-2shadow-lg">
                            <p>
                                Your GitHub repository should contain a
                                <span className="font-semibold"> README.md </span>
                                file explaining your project. Projects without a
                                proper README may be rejected during review.
                            </p>
                        </div>
                    </div>
                </div>                
                <input onChange={handleChange} name="githubUrl" value={project.githubUrl} type="text" placeholder="GitHub Repository URL *" className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                {errors.githubUrl && (<p className="text-red-500 text-sm">{errors.githubUrl}</p>)}
                <input onChange={handleChange} name="liveUrl"   value={project.liveUrl}   type="text" placeholder="Live Deployement URL" className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                <div className="flex gap-3 mt-3 active:scale-95">
                    <button type="button" onClick={() => submit("solo")}
                        disabled={Boolean(submitting || submitted)} aria-busy={submitting === "solo"}
                        className="bg-secondary hover:bg-accent text-white px-5 py-2 rounded-lg transition-all duration-300 disabled:cursor-not-allowed disabled:opacity-60">
                        {submitting === "solo" ? "Submitting…" : submitted === "solo" ? "Submitted" : "Submit Project"}
                    </button>
                </div>
                {errors.submit && (
                    <div className="bg-red-100 border border-red-400 text-red-700 px-4 py-2 rounded">
                        {errors.submit}
                    </div>
                )}
                {submitted === "solo" && (
                    <div>
                        <div className="rounded-lg bg-green-400 text-gray-900 px-4 py-2">Project Submitted Successfully Redirecting...</div>
                    </div>
                )}
            </div>
        </div>

        <h1 className="text-3xl font-bold text-center py-5 text-vanilla-custard">Group Project Submission</h1>
        <div className="flex flex-col lg:flex-row w-full pb-15 px-4 lg:px-5 gap-5">
            <div className="w-full lg:w-1/2 flex flex-col gap-4 p-5 bg-vanilla-custard border border-tan rounded-2xl shadow-lg transition-all duration-300 hover:shadow-2xl hover:-translate-y-1">
                <h2 className="font-semibold text-lg text-secondary border-b border-tan pb-2">Project Information</h2>
                <input onChange={handleGroupChange} name="project_name" value={groupProject.project_name} type="text" placeholder="Project Title *" className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                {groupErrors.projectName && (
                    <p className="text-red-500 text-sm">
                        {groupErrors.projectName}
                    </p>
                )}
                <select name="choice" value={groupProject.choice} onChange={handleGroupChange} className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none">
                    <option value="">Select Project Category *</option>
                    <option>AI/ML</option>
                    <option>Data Science</option>
                    <option>Web Development</option>
                    <option>Mobile App Development</option>
                    <option>Cloud Computing</option>
                    <option>Cybersecurity</option>
                    <option>Internet of Things (IoT)</option>
                    <option>Robotics</option>
                    <option>Embedded Systems</option>
                    <option>Blockchain</option>
                    <option>Computer Vision</option>
                    <option>Natural Language Processing (NLP)</option>
                    <option>DevOps</option>
                    <option>AR/VR</option>
                    <option>Other</option>
                </select>
                {groupErrors.choice && (
                    <p className="text-red-500 text-sm">
                        {groupErrors.choice}
                    </p>
                )}
                <div className="flex flex-col sm:flex-row gap-2">
                    <input onChange={handleGroupChange} name="tech1" value={groupProject.tech1} type="text" placeholder="Technology (e.g.React) *"  className="flex-1 min-w-0 p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                    <input onChange={handleGroupChange} name="tech2" value={groupProject.tech2} type="text" placeholder="Technology (e.g.Arduino)" className="flex-1 min-w-0 p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                    <input onChange={handleGroupChange} name="tech3" value={groupProject.tech3} type="text" placeholder="Language (e.g.Python)"  className="flex-1 min-w-0 p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                </div>
                {groupErrors.tech && (
                    <p className="text-red-500 text-sm">
                        {groupErrors.tech}
                    </p>
                )}
                <textarea onChange={handleGroupChange} maxLength={500} name="description" value={groupProject.description} placeholder="Detailed Description *" className="px-3 pt-3 pb-0 border border-misty-sage rounded-lg h-28 bg-white focus:border-accent focus:outline-none"></textarea>
                <div className="flex justify-between items-center">
                    {groupErrors.description && (
                        <p className="text-red-500 text-sm">
                            {groupErrors.description}
                        </p>
                    )}
                    <p className="text-sm text-gray-500 text-right">
                        {groupProject.description.length}/500
                    </p>
                </div>
            </div>

            <div className="w-full lg:w-1/2 flex flex-col gap-4 p-5 bg-vanilla-custard border border-tan rounded-2xl shadow-lg transition-all duration-300 hover:shadow-2xl hover:-translate-y-1">
                <h2 className="font-semibold text-lg text-secondary border-b border-tan pb-2">Team Memebers</h2>
                <input className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none" type="text"value={memberId}onChange={(e)=>setMemberId(e.target.value)}placeholder="Enter Student ID * (should be Registed at InnovationHub)"/>
                <button onClick={addMember} className="bg-accent hover:bg-sky text-white px-4 py-2 rounded-lg transition">Add Member</button>
                {
                    groupProject.studentList.map((s,index)=>(
                    <div key={index} className="flex justify-between items-center bg-light-blue p-2 rounded-lg">
                        <span>{s.studentId}</span>
                        <button onClick={() => removeMember(s.studentId)} className="bg-bloodstone text-white px-3 py-1 rounded-lg">
                            Delete
                        </button>
                    </div>
                    ))
                }
                {groupErrors.member && (
                    <p className="text-red-500 text-sm">
                        {groupErrors.member}
                    </p>
                )}            
            </div>

            <div className="w-full lg:w-1/2 flex flex-col gap-4 p-5 bg-vanilla-custard border border-tan rounded-2xl shadow-lg transition-all duration-300 hover:shadow-2xl hover:-translate-y-1">
                <div className="flex items-center gap-2 border-b border-tan pb-2">
                    <h2 className="font-semibold text-lg text-secondary">
                        Links & Assets
                    </h2>
                    <div className="relative group">
                        <Info size={18} className="text-accent cursor-help"/>
                        <div className="absolute left-1/2 -translate-x-1/2 top-7 hidden group-hover:block w-64 z-50 bg-secondary text-white text-xsrounded-lg px-3 py-2shadow-lg">
                            <p>
                                Your GitHub repository should contain a
                                <span className="font-semibold"> README.md </span>
                                file explaining your project. Projects without a
                                proper README may be rejected during review.
                            </p>
                        </div>
                    </div>
                </div> 
                <input onChange={handleGroupChange} name="githubUrl" value={groupProject.githubUrl} type="text" placeholder="GitHub Repository URL *" className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                {groupErrors.githubUrl && (
                    <p className="text-red-500 text-sm">{groupErrors.githubUrl}</p>
                )}
                <input onChange={handleGroupChange} name="liveUrl"   value={groupProject.liveUrl}   type="text" placeholder="Live Deployement URL" className="p-3 border border-misty-sage rounded-lg bg-white focus:border-accent focus:outline-none"/>
                <div className="flex gap-3 mt-3 active:scale-95">
                    <button type="button" onClick={() => submit("group")}
                        disabled={Boolean(submitting || submitted)} aria-busy={submitting === "group"}
                        className="bg-secondary hover:bg-accent text-white px-5 py-2 rounded-lg transition-all duration-300 disabled:cursor-not-allowed disabled:opacity-60">
                        {submitting === "group" ? "Submitting…" : submitted === "group" ? "Submitted" : "Submit Project"}
                    </button>
                </div>
                {groupErrors.submit && (
                    <div className="bg-red-100 border border-red-400 text-red-700 px-4 py-2 rounded">
                        {groupErrors.submit}
                    </div>
                )}
                {submitted === "group" && (
                    <div>
                        <div className="rounded-lg bg-green-400 text-gray-900 px-4 py-2">
                            Group Project Submitted Successfully Redirecting...
                        </div>
                    </div>
                )}
            </div>
        </div>
    </div>
  );
};

export default memo(SubmitProject);